[CmdletBinding()]
param(
    [switch]$Json
)

$ErrorActionPreference = "Stop"
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
$checks = New-Object System.Collections.Generic.List[object]

function Add-Check {
    param([string]$Name, [bool]$Ok, [string]$Detail, [bool]$Required = $true)
    $checks.Add([pscustomobject]@{
        name     = $Name
        ok       = $Ok
        required = $Required
        detail   = $Detail
    })
}

# Java
$javaCmd = Get-Command java -ErrorAction SilentlyContinue
if ($javaCmd) {
    $prevEap = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    $jv = (& java -version 2>&1 | Select-Object -First 1) -join " "
    $ErrorActionPreference = $prevEap
    Add-Check -Name "java" -Ok ($jv -match '"(2[5-9]|[3-9]\d)') -Detail $jv
} else {
    Add-Check -Name "java" -Ok $false -Detail "java not found on PATH"
}

# Maven wrapper
$mvnw = Join-Path $repoRoot "backend\mvnw.cmd"
Add-Check -Name "maven_wrapper" -Ok (Test-Path -LiteralPath $mvnw) -Detail $mvnw

# Node / npm
$nodeCmd = Get-Command node -ErrorAction SilentlyContinue
if ($nodeCmd) {
    $nv = (& node -v 2>&1 | Select-Object -First 1) -join ""
    Add-Check -Name "node" -Ok $true -Detail $nv
} else {
    Add-Check -Name "node" -Ok $false -Detail "node not found on PATH"
}

# Python 3.12 (prefer inference_service\.venv)
$venvPy = Join-Path $repoRoot "inference_service\.venv\Scripts\python.exe"
$pyExe = if (Test-Path -LiteralPath $venvPy) { $venvPy } else { (Get-Command python -ErrorAction SilentlyContinue).Source }
if ($pyExe) {
    $pv = (& $pyExe -c "import sys; print(sys.version.split()[0])" 2>&1 | Select-Object -First 1) -join ""
    Add-Check -Name "python_3_12" -Ok ($pv -match '^3\.12\.') -Detail "$pv ($pyExe)"
} else {
    Add-Check -Name "python_3_12" -Ok $false -Detail "Python 3.12 not found"
}

# uv
$uvCmd = Get-Command uv -ErrorAction SilentlyContinue
if ($uvCmd) {
    $uvv = (& uv --version 2>&1 | Select-Object -First 1) -join ""
    Add-Check -Name "uv" -Ok $true -Detail $uvv -Required $false
} else {
    Add-Check -Name "uv" -Ok $false -Detail "uv not found on PATH (optional when .venv exists)" -Required $false
}

# Docker Desktop & postgres:19.0-alpine3.23
$dockerCmd = Get-Command docker -ErrorAction SilentlyContinue
if ($dockerCmd) {
    $dv = (& docker info --format "{{.ServerVersion}}" 2>$null | Out-String).Trim()
    $dOk = ($LASTEXITCODE -eq 0 -and -not [string]::IsNullOrWhiteSpace($dv))
    Add-Check -Name "docker_daemon" -Ok $dOk -Detail $(if ($dOk) { "Docker Engine $dv" } else { "Docker daemon unreachable" })
    if ($dOk) {
        $pgImg = (& docker images -q "postgres:19.0-alpine3.23" 2>$null | Out-String).Trim()
        Add-Check -Name "postgres_19_image" -Ok (-not [string]::IsNullOrWhiteSpace($pgImg)) -Detail $(if ($pgImg) { "postgres:19.0-alpine3.23 ($pgImg)" } else { "image not present locally" })
    }
} else {
    Add-Check -Name "docker_daemon" -Ok $false -Detail "docker not found on PATH"
}

# GPU / CUDA probe (optional — CPU fallback supported)
if (Test-Path -LiteralPath $venvPy) {
    $cudaRaw = (& $venvPy -c "import torch, json; print(json.dumps({'cuda': bool(torch.cuda.is_available()), 'torch': torch.__version__, 'device': torch.cuda.get_device_name(0) if torch.cuda.is_available() else 'cpu'}))" 2>&1 | Select-Object -Last 1)
    try {
        $cj = $cudaRaw | ConvertFrom-Json
        $detail = if ($cj.cuda) { "CUDA available: $($cj.device) (torch $($cj.torch))" } else { "CPU fallback (torch $($cj.torch))" }
        Add-Check -Name "pytorch_compute" -Ok $true -Detail $detail -Required $false
    } catch {
        Add-Check -Name "pytorch_compute" -Ok $false -Detail "$cudaRaw" -Required $false
    }
}

# Disk headroom on project drive
$drv = [System.IO.Path]::GetPathRoot($repoRoot).TrimEnd('\', ':')
$vol = Get-Volume -DriveLetter $drv -ErrorAction SilentlyContinue
if ($vol) {
    $freeGb = [math]::Round($vol.SizeRemaining / 1GB, 2)
    Add-Check -Name "disk_headroom" -Ok ($freeGb -ge 5.0) -Detail "${drv}: ${freeGb} GB free"
} else {
    Add-Check -Name "disk_headroom" -Ok $false -Detail "Unable to query volume ${drv}: (run outside sandbox if restricted)" -Required $false
}

# Port inventory (informational)
$ports = @(5434, 5435, 8088, 5440, 5442, 8081, 8090, 5173)
$inUse = @()
foreach ($p in $ports) {
    $c = Get-NetTCPConnection -LocalPort $p -State Listen -ErrorAction SilentlyContinue
    if ($c) { $inUse += "$p" }
}
Add-Check -Name "ports_snapshot" -Ok $true -Detail ("listening=[" + ($inUse -join ",") + "] (5434/5435/8088 protected)") -Required $false

$checksArr = $checks.ToArray()
$allReqOk = @($checksArr | Where-Object { $_.required -and (-not $_.ok) }).Count -eq 0
$result = [pscustomobject]@{
    repoRoot   = $repoRoot
    allOk      = $allReqOk
    checks     = $checksArr
}

if ($Json) {
    $result | ConvertTo-Json -Depth 5
} else {
    Write-Output "=== SOMNISENSE ADVANCED Prerequisite Check ==="
    Write-Output "Repo Root: $repoRoot"
    foreach ($c in $checks) {
        $tag = if ($c.ok) { "[PASS]" } elseif ($c.required) { "[FAIL]" } else { "[WARN]" }
        Write-Output ("  {0} {1,-20} {2}" -f $tag, $c.name, $c.detail)
    }
    Write-Output ("Overall Required Checks: {0}" -f $(if ($allReqOk) { "PASS" } else { "FAIL" }))
}
if (-not $allReqOk) { exit 1 }
exit 0
