[CmdletBinding()]
param(
    [string]$BundleId = "P6B_Hardened6B_DualPath_PlattCal_v1",
    [switch]$Json
)

$ErrorActionPreference = "Stop"
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
Import-Module -Force (Join-Path $repoRoot "scripts\runtime\RuntimeCommon.psm1")

$findings = New-Object System.Collections.Generic.List[object]
$checks = New-Object System.Collections.Generic.List[object]

function Add-IndCheck {
    param([string]$Name, [bool]$Ok, [string]$Detail)
    $checks.Add([pscustomobject]@{ name = $Name; ok = $Ok; detail = $Detail })
}

# 1. Scan active executable code & runtime config for forbidden external drive defaults
$activeDirs = @(
    "src",
    "backend\src\main",
    "frontend\src",
    "inference_service\somnisense_inference",
    "inference_service\scripts",
    "simulator\somnisense_sim",
    "simulator_service\somnisense_sim_service",
    "scripts"
)
$activeExts = @(".py", ".java", ".ts", ".tsx", ".js", ".mjs", ".ps1", ".psm1", ".yml", ".yaml", ".properties", ".toml")
$badPat = '(?i)(?<![A-Za-z0-9_])[IF]:[\\/]+|C:[\\/]+SOMNISENSE_ADVANCED_DATA|SOMNISENSE_ADVANCED_DATA[\\/]+(?:experiment_outputs|manifests|runtime_bundles|app_storage)'
$badHits = New-Object System.Collections.Generic.List[string]
foreach ($relDir in $activeDirs) {
    $fullDir = Join-Path $repoRoot $relDir
    if (-not (Test-Path -LiteralPath $fullDir)) { continue }
    $files = Get-ChildItem -LiteralPath $fullDir -Recurse -File | Where-Object {
        $_.Extension.ToLowerInvariant() -in $activeExts -and
        $_.FullName -notmatch '\\(\.venv|__pycache__|node_modules|target)\\' -and
        $_.Name -ne "check-project-independence.ps1"
    }
    foreach ($f in $files) {
        $lineNo = 0
        foreach ($line in [System.IO.File]::ReadLines($f.FullName)) {
            $lineNo++
            if ($line -match $badPat) {
                $relFile = $f.FullName.Substring($repoRoot.Length).TrimStart('\') -replace '\\', '/'
                $badHits.Add("${relFile}:${lineNo}: $($line.Trim())")
            }
        }
    }
}
Add-IndCheck -Name "active_code_external_paths" -Ok ($badHits.Count -eq 0) -Detail $(if ($badHits.Count -eq 0) { "0 active I:/F:/external-data refs" } else { "$($badHits.Count) hit(s): $($badHits[0])" })
foreach ($h in $badHits) { $findings.Add($h) }

# 2. Check for reparse points / symlinks / junctions under repo root (excluding vendor dirs)
$skipTop = @(".git", "node_modules", ".venv", "venv", "target")
$reparseHits = New-Object System.Collections.Generic.List[string]
$q = New-Object "System.Collections.Generic.Queue[string]"
$q.Enqueue($repoRoot)
while ($q.Count -gt 0) {
    $cur = $q.Dequeue()
    try {
        foreach ($entry in [System.IO.Directory]::GetFileSystemEntries($cur)) {
            $name = [System.IO.Path]::GetFileName($entry)
            if ($skipTop -contains $name) { continue }
            $item = Get-Item -LiteralPath $entry -Force -ErrorAction SilentlyContinue
            if (-not $item) { continue }
            if (($item.Attributes -band [System.IO.FileAttributes]::ReparsePoint) -ne 0) {
                $reparseHits.Add($entry.Substring($repoRoot.Length).TrimStart('\'))
            } elseif ($item.PSIsContainer) {
                $q.Enqueue($entry)
            }
        }
    } catch {
        $findings.Add("Reparse scan could not read directory: $($cur.Substring($repoRoot.Length).TrimStart('\')) ($($_.Exception.Message))")
    }
}
Add-IndCheck -Name "no_reparse_points" -Ok ($reparseHits.Count -eq 0) -Detail $(if ($reparseHits.Count -eq 0) { "0 symlinks/junctions" } else { "$($reparseHits.Count) found: $($reparseHits -join ', ')" })

# 3. Verify local P6B runtime bundle (28 files, SHA-256 + calibrator commitment)
$bundlesRoot = Join-Path $repoRoot "data\runtime_bundles"
try {
    $b = Test-ModelBundleIntegrity -BundlesRoot $bundlesRoot -BundleId $BundleId
    Add-IndCheck -Name "local_p6b_bundle" -Ok $b.Verified -Detail ("{0} v{1} ({2} artifacts, SHA-256 & cal verified)" -f $b.BundleId, $b.BundleVersion, $b.ArtifactCount)
} catch {
    Add-IndCheck -Name "local_p6b_bundle" -Ok $false -Detail $_.Exception.Message
}

# 4. Verify centralized Python path resolution stays inside canonical project root
$venvPy = Join-Path $repoRoot "inference_service\.venv\Scripts\python.exe"
if (Test-Path -LiteralPath $venvPy) {
    $rootsJson = (& $venvPy -c "import json; from somnisense_advanced.paths import describe_configured_roots; print(json.dumps(describe_configured_roots()))" 2>&1 | Select-Object -Last 1)
    try {
        $rj = $rootsJson | ConvertFrom-Json
        $normRepo = ([System.IO.Path]::GetFullPath($repoRoot)).TrimEnd('\')
        $allInside = $true
        foreach ($prop in $rj.PSObject.Properties) {
            $val = ([System.IO.Path]::GetFullPath([string]$prop.Value)).TrimEnd('\')
            if (-not ($val.Equals($normRepo, [System.StringComparison]::OrdinalIgnoreCase) -or $val.StartsWith($normRepo + '\', [System.StringComparison]::OrdinalIgnoreCase))) {
                $allInside = $false
            }
        }
        Add-IndCheck -Name "python_paths_contained" -Ok $allInside -Detail $(if ($allInside) { "all 5 roots under project root" } else { "external root detected: $rootsJson" })
    } catch {
        Add-IndCheck -Name "python_paths_contained" -Ok $false -Detail "$rootsJson"
    }
} else {
    Add-IndCheck -Name "python_paths_contained" -Ok $false -Detail "inference_service\.venv\Scripts\python.exe not found"
}

# 5. Confirm zero private pseudonym maps copied into data/
$privFiles = @()
$dataDir = Join-Path $repoRoot "data"
if (Test-Path -LiteralPath $dataDir) {
    $privFiles = @(Get-ChildItem -LiteralPath $dataDir -Recurse -File -Filter "*PRIVATE*" -ErrorAction SilentlyContinue | ForEach-Object { $_.Name })
}
Add-IndCheck -Name "no_private_maps_in_data" -Ok ($privFiles.Count -eq 0) -Detail $(if ($privFiles.Count -eq 0) { "0 *PRIVATE* files under data/" } else { "found: $($privFiles -join ', ')" })

# 6. Confirm zero pickle files under data/runtime_bundles/ or data/datasets/ or data/research_artifacts/
$pklFiles = @()
foreach ($sub in @("data\runtime_bundles", "data\datasets", "data\research_artifacts")) {
    $sd = Join-Path $repoRoot $sub
    if (Test-Path -LiteralPath $sd) {
        $pklFiles += @(Get-ChildItem -LiteralPath $sd -Recurse -File | Where-Object { $_.Extension.ToLowerInvariant() -in @(".pkl", ".pickle", ".joblib", ".dill") } | ForEach-Object { $_.Name })
    }
}
Add-IndCheck -Name "no_pickle_artifacts" -Ok ($pklFiles.Count -eq 0) -Detail $(if ($pklFiles.Count -eq 0) { "0 pickle/joblib/dill files in provisioned data dirs" } else { "found: $($pklFiles -join ', ')" })

$checksArr = $checks.ToArray()
$findingsArr = $findings.ToArray()
$allOk = @($checksArr | Where-Object { -not $_.ok }).Count -eq 0
$result = [pscustomobject]@{
    repoRoot = $repoRoot
    allOk    = $allOk
    checks   = $checksArr
    findings = $findingsArr
}
if ($Json) {
    $result | ConvertTo-Json -Depth 5
} else {
    Write-Output "=== SOMNISENSE ADVANCED Project Directory Independence Check ==="
    foreach ($c in $checks) {
        $tag = if ($c.ok) { "[PASS]" } else { "[FAIL]" }
        Write-Output ("  {0} {1,-28} {2}" -f $tag, $c.name, $c.detail)
    }
    Write-Output ("Overall: {0}" -f $(if ($allOk) { "PASS" } else { "FAIL" }))
}
if (-not $allOk) { exit 1 }
exit 0
