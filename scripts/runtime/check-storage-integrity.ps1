<#
.SYNOPSIS
    Read-only DB-to-blob storage integrity and orphan auditor for persistent UAT or disposable smoke storage.
.NOTES
    Never deletes, moves, or modifies any database row or file on disk.
    Default healthy=true requires zero missing blobs, zero checksum mismatches, and zero malformed hashes.
    Orphan files (e.g. crash-interrupted attempts/) are reported in orphanFiles; pass -FailOnOrphans to exit non-zero on orphans.
#>
[CmdletBinding()]
param(
    [ValidateSet("uat", "smoke")][string]$Mode = "uat",
    [string]$RuntimeRoot = "",
    [string]$ContainerName = "",
    [string]$DbName = "",
    [string]$StorageRoot = "",
    [switch]$FailOnOrphans,
    [switch]$Json
)

$ErrorActionPreference = "Stop"
Import-Module -Force (Join-Path $PSScriptRoot "RuntimeCommon.psm1")

$repoRoot = Resolve-RepoRoot
$effectiveRuntimeRoot = Get-DefaultRuntimeRoot -Override $RuntimeRoot -RepoRoot $repoRoot -Mode $Mode

if (-not $ContainerName) {
    $ContainerName = if ($Mode -eq "uat") { "somnisense-uat-pg19" } else {
        $st = Read-RuntimeState -RuntimeRoot $effectiveRuntimeRoot
        if ($st -and $st.container) { [string]$st.container.name } else { "" }
    }
}
if (-not $DbName) {
    $DbName = if ($Mode -eq "uat") { "somnisense_uat_db" } else {
        $st = Read-RuntimeState -RuntimeRoot $effectiveRuntimeRoot
        if ($st -and $st.container) { [string]$st.container.dbName } else { "" }
    }
}
if (-not $StorageRoot) {
    $StorageRoot = if ($Mode -eq "uat") { Join-Path $effectiveRuntimeRoot "app_storage" } else {
        $st = Read-RuntimeState -RuntimeRoot $effectiveRuntimeRoot
        if ($st) { [string]$st.storageRoot } else { "" }
    }
}

if (-not $ContainerName -or -not $DbName -or -not $StorageRoot) {
    throw (New-RuntimeFailure -Category "STORAGE_AUDIT_ERROR" -Message "Could not determine container, dbName, or storageRoot for mode=$Mode.")
}
$resolvedStorage = Resolve-ApprovedLocalPath -CandidatePath $StorageRoot -RepoRoot $repoRoot -Label "StorageRoot"

$cStatus = (& docker inspect --format "{{.State.Status}}" $ContainerName 2>$null | Out-String).Trim()
if ($LASTEXITCODE -ne 0 -or $cStatus -ne "running") {
    throw (New-RuntimeFailure -Category "STORAGE_AUDIT_ERROR" -Message "PostgreSQL container $ContainerName is not running (state=$cStatus).")
}

# Validate ownership marker if present against expected mode/dbName
$expectedOwnerMode = if ($Mode -eq "uat") { "persistent-uat" } else { "disposable-smoke" }
$ownerMarker = $null
if (Test-Path -LiteralPath (Join-Path $resolvedStorage ".somnisense-storage-owner.json")) {
    $ownerMarker = Test-StorageOwnershipMarker -StorageRoot $resolvedStorage -ExpectedMode $expectedOwnerMode -ExpectedDbName $DbName
}

# Collect referenced (source, uri, sha256) rows across all blob-referencing tables as JSON (read-only, delimiter-safe)
$sql = @"
SELECT COALESCE(json_agg(row_to_json(t)), '[]'::json) FROM (
    SELECT 'stream_assets' AS source, storage_uri AS uri, COALESCE(sha256_hex, '') AS sha256 FROM stream_assets WHERE storage_uri IS NOT NULL AND storage_uri <> ''
    UNION ALL
    SELECT 'study_asset_versions' AS source, storage_uri AS uri, COALESCE(sha256_hex, '') AS sha256 FROM study_asset_versions WHERE storage_uri IS NOT NULL AND storage_uri <> ''
    UNION ALL
    SELECT 'prediction_runs' AS source, output_npz_uri AS uri, COALESCE(output_npz_sha256, '') AS sha256 FROM prediction_runs WHERE output_npz_uri IS NOT NULL AND output_npz_uri <> ''
    UNION ALL
    SELECT 'clinical_reports_pdf' AS source, pdf_storage_uri AS uri, COALESCE(pdf_sha256, '') AS sha256 FROM clinical_reports WHERE pdf_storage_uri IS NOT NULL AND pdf_storage_uri <> ''
    UNION ALL
    SELECT 'clinical_reports_patient_pdf' AS source, patient_pdf_storage_uri AS uri, COALESCE(patient_pdf_sha256, '') AS sha256 FROM clinical_reports WHERE patient_pdf_storage_uri IS NOT NULL AND patient_pdf_storage_uri <> ''
) t;
"@

$prevEap = $ErrorActionPreference
$ErrorActionPreference = "Continue"
try {
    $sqlOutput = $sql -replace "`r`n", "`n" | & docker exec -i $ContainerName psql -v ON_ERROR_STOP=1 -U somnisense_pg_admin -d $DbName -t -A 2>&1
    $sqlExit = $LASTEXITCODE
} finally {
    $ErrorActionPreference = $prevEap
}
$sqlLines = @($sqlOutput | ForEach-Object { "$_" })
$sqlErrors = @($sqlLines | Where-Object { $_ -match '^\s*(ERROR|FATAL|PANIC):' })
if ($sqlExit -ne 0 -or $sqlErrors.Count -gt 0) {
    $detail = if ($sqlErrors.Count -gt 0) { $sqlErrors -join " | " } else { $sqlLines -join " | " }
    throw (New-RuntimeFailure -Category "STORAGE_AUDIT_ERROR" -Message "Failed querying DB blob references from $ContainerName/$DbName (exit=$sqlExit): $detail")
}
$jsonPayload = (@($sqlLines | Where-Object { $_ -notmatch '^\s*NOTICE:' }) -join "`n").Trim()
if ([string]::IsNullOrWhiteSpace($jsonPayload)) {
    throw (New-RuntimeFailure -Category "STORAGE_AUDIT_ERROR" -Message "Empty JSON response from DB blob reference query.")
}
$parsedJson = $jsonPayload | ConvertFrom-Json
$dbRows = New-Object System.Collections.Generic.List[object]
if ($null -ne $parsedJson) {
    foreach ($item in $parsedJson) {
        if ($null -ne $item) { $dbRows.Add($item) }
    }
}

$referencedRel = New-Object "System.Collections.Generic.HashSet[string]" ([System.StringComparer]::OrdinalIgnoreCase)
$matched = 0
$unverified = 0
$missing = New-Object System.Collections.Generic.List[string]
$mismatched = New-Object System.Collections.Generic.List[string]
$storagePrefix = $resolvedStorage.TrimEnd('\') + '\'

foreach ($row in $dbRows) {
    $src = [string]$row.source
    $rawUri = [string]$row.uri
    $expSha = ([string]$row.sha256).Trim().ToLowerInvariant()
    if ([string]::IsNullOrWhiteSpace($rawUri)) { continue }
    $uri = ($rawUri.Trim() -replace '\\', '/').TrimStart('/')

    # STORAGE-01: Reject traversal, drive/ADS colons, UNC/rooted paths, and control chars from DB URIs
    if ($rawUri -match '[\x00-\x1f]' -or $rawUri -match '^(\\\\|//)' -or $rawUri.Contains(":") -or $uri -match '(^|/)\.\.(/|$)' -or [System.IO.Path]::IsPathRooted($rawUri)) {
        $mismatched.Add("${src}:UNSAFE_URI:${rawUri}")
        continue
    }
    [void]$referencedRel.Add($uri)

    $candidatePath = Join-Path $resolvedStorage ($uri -replace '/', '\')
    $fullPath = [System.IO.Path]::GetFullPath($candidatePath)
    if (-not $fullPath.StartsWith($storagePrefix, [System.StringComparison]::OrdinalIgnoreCase)) {
        $mismatched.Add("${src}:OUTSIDE_STORAGE_ROOT:${uri}")
        continue
    }
    $reparse = Test-ReparsePointInPath -FullPath $fullPath
    if ($reparse) {
        $mismatched.Add("${src}:REPARSE_POINT:${uri}")
        continue
    }
    if (-not (Test-Path -LiteralPath $fullPath -PathType Leaf)) {
        $missing.Add("${src}:${uri}")
        continue
    }
    if (-not $expSha) {
        $unverified++
        continue
    }
    if ($expSha -notmatch '^[a-f0-9]{64}$') {
        $mismatched.Add("${src}:MALFORMED_SHA256:${uri}")
        continue
    }
    $actualSha = (Get-FileHash -LiteralPath $fullPath -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($actualSha -ne $expSha) {
        $mismatched.Add("${src}:${uri}")
        continue
    }
    $matched++
}

# Scan disk files excluding internal ownership marker
$orphans = New-Object System.Collections.Generic.List[string]
$diskCount = 0
if (Test-Path -LiteralPath $resolvedStorage) {
    $files = Get-ChildItem -LiteralPath $resolvedStorage -Recurse -File -Force
    foreach ($f in $files) {
        $rel = $f.FullName.Substring($resolvedStorage.Length).TrimStart('\', '/').Replace('\', '/')
        if ($rel -eq ".somnisense-storage-owner.json") { continue }
        $diskCount++
        if (-not $referencedRel.Contains($rel)) {
            $orphans.Add($rel)
        }
    }
}

$report = [pscustomobject]@{
    mode              = $Mode
    containerName     = $ContainerName
    dbName            = $DbName
    storageRoot       = $resolvedStorage
    ownerMarkerExists = ($null -ne $ownerMarker)
    dbRowCount        = $dbRows.Count
    dbReferencedCount = $referencedRel.Count
    diskFileCount     = $diskCount
    matchedCount      = $matched
    unverifiedCount   = $unverified
    missingCount      = $missing.Count
    mismatchCount     = $mismatched.Count
    orphanCount       = $orphans.Count
    missingBlobs      = @($missing)
    checksumMismatch  = @($mismatched)
    orphanFiles       = @($orphans)
    healthy           = ($missing.Count -eq 0 -and $mismatched.Count -eq 0 -and ((-not $FailOnOrphans) -or $orphans.Count -eq 0))
}

if ($Json) {
    $report | ConvertTo-Json -Depth 5
} else {
    Write-Output "=== SOMNISENSE Storage Integrity Audit ($($Mode.ToUpper())) ==="
    Write-Output ("DB / Storage : {0}/{1} <-> {2}" -f $ContainerName, $DbName, $resolvedStorage)
    Write-Output ("Owner Marker : {0}" -f $report.ownerMarkerExists)
    Write-Output ("References   : rows={0} | unique={1} | disk={2} | matched={3} | unverified={4} | missing={5} | mismatch={6} | orphans={7}" -f $report.dbRowCount, $report.dbReferencedCount, $report.diskFileCount, $report.matchedCount, $report.unverifiedCount, $report.missingCount, $report.mismatchCount, $report.orphanCount)
    if ($missing.Count -gt 0) { Write-Warning ("Missing blobs: " + ($missing -join ", ")) }
    if ($mismatched.Count -gt 0) { Write-Warning ("Checksum mismatches: " + ($mismatched -join ", ")) }
    if ($orphans.Count -gt 0) { Write-Warning ("Orphan files (NOT deleted): " + ($orphans -join ", ")) }
}
if (-not $report.healthy) { exit 1 }
exit 0
