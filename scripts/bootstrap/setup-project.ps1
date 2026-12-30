[CmdletBinding()]
param(
    [switch]$RunOfflineSync
)

$ErrorActionPreference = "Stop"
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path

Write-Output "=== SOMNISENSE ADVANCED Non-Destructive Project Setup ==="
Write-Output "Project Root: $repoRoot"

$dirs = @(
    "data\datasets",
    "data\local_runtime\app_storage",
    "data\research_artifacts",
    "data\runtime_bundles"
)
foreach ($rel in $dirs) {
    $full = Join-Path $repoRoot $rel
    if (-not (Test-Path -LiteralPath $full)) {
        New-Item -ItemType Directory -Force -Path $full | Out-Null
        Write-Output "  [CREATED] $rel"
    } else {
        Write-Output "  [EXISTS]  $rel"
    }
}

$envTarget = Join-Path $repoRoot ".env"
if (-not (Test-Path -LiteralPath $envTarget)) {
    Write-Output "  [INFO]    .env not present (copy .env.example -> .env manually and fill local non-default passwords if using manual mode)."
} else {
    Write-Output "  [EXISTS]  .env (preserved; not modified)"
}

if ($RunOfflineSync) {
    $uvCmd = Get-Command uv -ErrorAction SilentlyContinue
    if (-not $uvCmd) {
        throw "uv is required for -RunOfflineSync."
    }
    Write-Output "Running offline uv sync in inference_service/..."
    Push-Location (Join-Path $repoRoot "inference_service")
    try {
        & uv sync --frozen --offline
        if ($LASTEXITCODE -ne 0) {
            throw "Offline uv sync failed with exit code $LASTEXITCODE."
        }
    } finally {
        Pop-Location
    }
} else {
    Write-Output ""
    Write-Output "Recommended offline dependency commands (when provisioning a fresh clone):"
    Write-Output "  1. inference_service: uv sync --frozen --offline"
    Write-Output "  2. frontend:          npm ci --offline"
    Write-Output "  3. backend:           .\mvnw.cmd -o test-compile"
    Write-Output ""
    Write-Output "Next verification: .\scripts\bootstrap\verify-dependencies.ps1"
}
exit 0
