[CmdletBinding()]
param(
    [string]$BundleId = "P6B_Hardened6B_DualPath_PlattCal_v1",
    [switch]$Json
)

$ErrorActionPreference = "Stop"
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
Import-Module -Force (Join-Path $repoRoot "scripts\runtime\RuntimeCommon.psm1")

$checks = New-Object System.Collections.Generic.List[object]
function Add-DepCheck {
    param([string]$Name, [bool]$Ok, [string]$Detail)
    $checks.Add([pscustomobject]@{ name = $Name; ok = $Ok; detail = $Detail })
}

foreach ($item in @(
    @{ name = "root_pyproject"; rel = "pyproject.toml" },
    @{ name = "root_uv_lock"; rel = "uv.lock" },
    @{ name = "inference_pyproject"; rel = "inference_service\pyproject.toml" },
    @{ name = "inference_uv_lock"; rel = "inference_service\uv.lock" },
    @{ name = "inference_venv_python"; rel = "inference_service\.venv\Scripts\python.exe" },
    @{ name = "backend_pom"; rel = "backend\pom.xml" },
    @{ name = "backend_mvnw"; rel = "backend\mvnw.cmd" },
    @{ name = "frontend_package_json"; rel = "frontend\package.json" },
    @{ name = "frontend_package_lock"; rel = "frontend\package-lock.json" },
    @{ name = "frontend_vite_bin"; rel = "frontend\node_modules\vite\bin\vite.js" },
    @{ name = "dataset_manifest"; rel = "data\datasets\DATASET_MANIFEST.json" }
)) {
    $full = Join-Path $repoRoot $item.rel
    Add-DepCheck -Name $item.name -Ok (Test-Path -LiteralPath $full) -Detail $item.rel
}

# P6B local runtime bundle full SHA-256 + calibrator commitment check
$bundlesRoot = Join-Path $repoRoot "data\runtime_bundles"
try {
    $b = Test-ModelBundleIntegrity -BundlesRoot $bundlesRoot -BundleId $BundleId
    $bPrefix = if ($b.BundleSha256 -and $b.BundleSha256.Length -ge 12) { $b.BundleSha256.Substring(0, 12) } else { $b.BundleSha256 }
    $cPrefix = if ($b.CalibratorSha256 -and $b.CalibratorSha256.Length -ge 12) { $b.CalibratorSha256.Substring(0, 12) } else { "none" }
    Add-DepCheck -Name "p6b_bundle_integrity" -Ok $b.Verified -Detail ("{0} v{1} artifacts={2} bundle={3} cal={4}" -f $b.BundleId, $b.BundleVersion, $b.ArtifactCount, $bPrefix, $cPrefix)
} catch {
    Add-DepCheck -Name "p6b_bundle_integrity" -Ok $false -Detail $_.Exception.Message
}

# Verify Python packages import cleanly in inference_service\.venv
$venvPy = Join-Path $repoRoot "inference_service\.venv\Scripts\python.exe"
if (Test-Path -LiteralPath $venvPy) {
    $impOut = (& $venvPy -c "import somnisense_advanced, somnisense_advanced.paths, somnisense_inference, fastapi, torch, numpy, scipy, sklearn, soundfile; print('IMPORTS_OK')" 2>&1 | Select-Object -Last 1) -join ""
    Add-DepCheck -Name "python_runtime_imports" -Ok ($impOut.Trim() -eq "IMPORTS_OK") -Detail $impOut.Trim()
}

$checksArr = $checks.ToArray()
$allOk = @($checksArr | Where-Object { -not $_.ok }).Count -eq 0
$out = [pscustomobject]@{ repoRoot = $repoRoot; allOk = $allOk; checks = $checksArr }
if ($Json) {
    $out | ConvertTo-Json -Depth 5
} else {
    Write-Output "=== SOMNISENSE ADVANCED Dependency Verification ==="
    foreach ($c in $checks) {
        $tag = if ($c.ok) { "[PASS]" } else { "[FAIL]" }
        Write-Output ("  {0} {1,-24} {2}" -f $tag, $c.name, $c.detail)
    }
    Write-Output ("Overall: {0}" -f $(if ($allOk) { "PASS" } else { "FAIL" }))
}
if (-not $allOk) { exit 1 }
exit 0
