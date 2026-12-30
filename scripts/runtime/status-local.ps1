[CmdletBinding()]
param(
    [ValidateSet("uat", "smoke", "local")][string]$Mode = "uat",
    [string]$RuntimeRoot = "",
    [switch]$Json
)

$ErrorActionPreference = "Stop"
Import-Module -Force (Join-Path $PSScriptRoot "RuntimeCommon.psm1")

$repoRoot = Resolve-RepoRoot
$effectiveRuntimeRoot = Get-DefaultRuntimeRoot -Override $RuntimeRoot -RepoRoot $repoRoot -Mode $Mode
$state = Read-RuntimeState -RuntimeRoot $effectiveRuntimeRoot
if (-not $state) {
    $emptyOut = [pscustomobject]@{
        active      = $false
        mode        = $Mode
        runId       = $null
        message     = "No active $Mode runtime state found."
        runtimeRoot = $effectiveRuntimeRoot
    }
    if ($Json) { $emptyOut | ConvertTo-Json -Depth 5 } else { Write-Output "STATUS: STOPPED (no active $Mode runtime session under $effectiveRuntimeRoot)" }
    exit 0
}

$secrets = $null
$secretAclOk = $false
if ($state.secretsFile -and (Test-Path -LiteralPath $state.secretsFile)) {
    $secretAclOk = Test-ProtectedSecretFileAcl -Path $state.secretsFile
    $secrets = Get-Content -LiteralPath $state.secretsFile -Raw -Encoding UTF8 | ConvertFrom-Json
}

$simulatorEnabled = ($state.PSObject.Properties.Name -contains "simulatorEnabled") -and [bool]$state.simulatorEnabled

$pgState = "UNKNOWN"
$pgReady = $false
if ($state.container -and $state.container.id) {
    $cStateRaw = & docker inspect --format "{{.State.Status}}" $state.container.id 2>$null
    if ($LASTEXITCODE -eq 0 -and $cStateRaw) {
        $pgState = $cStateRaw.Trim()
        if ($pgState -eq "running") {
            & docker exec $state.container.id pg_isready -U somnisense_pg_admin -d $state.container.dbName 2>$null | Out-Null
            $pgReady = ($LASTEXITCODE -eq 0)
        }
    } else {
        $pgState = "REMOVED"
    }
}

$procStatuses = @()
foreach ($p in @($state.processes)) {
    $wmi = Get-CimInstance Win32_Process -Filter "ProcessId=$($p.pid)" -ErrorAction SilentlyContinue
    $match = Test-OwnedProcessMatch -RecordedProcess $p -LiveWmiProcess $wmi
    $procStatuses += [pscustomobject]@{
        role  = $p.role
        pid   = $p.pid
        alive = $match.Alive
        owned = $match.Owned
        note  = $match.Reason
    }
}

$infHealth = $null
$cudaStatus = $null
if ($secrets -and ($secrets.PSObject.Properties.Name -contains "TOK_INF") -and $secrets.TOK_INF) {
    try { $infHealth = Invoke-RestMethod -Uri "http://127.0.0.1:8090/internal/v1/health" -Headers @{ "X-Internal-Service-Token" = $secrets.TOK_INF } -TimeoutSec 3 -ErrorAction Stop } catch {}
    try { $cudaStatus = Invoke-RestMethod -Uri "http://127.0.0.1:8090/internal/v1/cuda-status" -Headers @{ "X-Internal-Service-Token" = $secrets.TOK_INF } -TimeoutSec 3 -ErrorAction Stop } catch {}
}

$simHealth = $null
if ($simulatorEnabled -and $secrets -and ($secrets.PSObject.Properties.Name -contains "TOK_SIM") -and $secrets.TOK_SIM) {
    try { $simHealth = Invoke-RestMethod -Uri "http://127.0.0.1:8091/internal/v1/health" -Headers @{ "X-Internal-Service-Token" = $secrets.TOK_SIM } -TimeoutSec 3 -ErrorAction Stop } catch {}
}

$beHealth = $null
$beReady = $null
try { $beHealth = Invoke-RestMethod -Uri "http://127.0.0.1:8081/actuator/health" -TimeoutSec 3 -ErrorAction Stop } catch {}
try { $beReady = Invoke-RestMethod -Uri "http://127.0.0.1:8081/actuator/health/readiness" -TimeoutSec 3 -ErrorAction Stop } catch {}

$feOk = $false
$feProxyStatus = $null
try {
    $feRoot = Invoke-WebRequest -Uri "http://127.0.0.1:5173/" -UseBasicParsing -TimeoutSec 3 -ErrorAction Stop
    $feOk = ($feRoot.StatusCode -eq 200)
    $feProxy = Invoke-RestMethod -Uri "http://127.0.0.1:5173/actuator/health" -TimeoutSec 3 -ErrorAction Stop
    $feProxyStatus = $feProxy.status
} catch {}

$stateMode = if ($state.PSObject.Properties.Name -contains "mode") { [string]$state.mode } else { $Mode }
$dbLife = if ($state.PSObject.Properties.Name -contains "dbLifecycle") { [string]$state.dbLifecycle } else { "UNKNOWN" }
$migLabel = if ($state.PSObject.Properties.Name -contains "migrationVersion") { [string]$state.migrationVersion } else { "unknown" }
$authLabel = if ($state.PSObject.Properties.Name -contains "authMode") { [string]$state.authMode } else { "local-dev" }

$summary = [pscustomobject]@{
    active           = $true
    mode             = $stateMode
    dbLifecycle      = $dbLife
    runId            = $state.runId
    worktree         = $state.worktreePath
    commit           = $state.repoCommit
    authMode         = $authLabel
    migrationVersion = $migLabel
    forceRlsTables   = $state.forceRlsTables
    totalTables      = $state.totalTables
    storageRoot      = $state.storageRoot
    secretAclOk      = $secretAclOk
    simulatorEnabled = $simulatorEnabled
    postgres         = [pscustomobject]@{
        containerName = if ($state.container) { $state.container.name } else { $null }
        volumeName    = if ($state.container) { $state.container.volumeName } else { $null }
        hostPort      = if ($state.container) { $state.container.hostPort } else { $null }
        state         = $pgState
        ready         = $pgReady
    }
    processes        = $procStatuses
    inference        = [pscustomobject]@{
        status         = if ($infHealth) { $infHealth.status } else { "DOWN" }
        torchDevice    = if ($infHealth) { $infHealth.torch_device } else { $null }
        bundleVerified = if ($infHealth -and $infHealth.runtime_bundle) { $infHealth.runtime_bundle.manifest_verified } else { $false }
        cudaBusy       = if ($cudaStatus -ne $null) { $cudaStatus.busy } else { $null }
    }
    simulator        = [pscustomobject]@{
        enabled     = $simulatorEnabled
        status      = if (-not $simulatorEnabled) { "DISABLED" } elseif ($simHealth) { $simHealth.status } else { "DOWN" }
        activeSlots = if ($simHealth) { $simHealth.active_playback_slots } else { $null }
    }
    backend          = [pscustomobject]@{
        health    = if ($beHealth) { $beHealth.status } else { "DOWN" }
        readiness = if ($beReady) { $beReady.status } else { "DOWN" }
    }
    frontend         = [pscustomobject]@{
        reachable   = $feOk
        proxyHealth = $feProxyStatus
        url         = "http://127.0.0.1:5173/"
    }
    warnings         = @($state.warnings)
}

if ($Json) {
    $summary | ConvertTo-Json -Depth 6
    exit 0
}

Write-Output ("=== SOMNISENSE ADVANCED Runtime Status ({0}) ===" -f $summary.mode.ToUpper())
Write-Output ("Run ID        : {0} ({1}, {2}, DB={3}, secretAclOk={4})" -f $summary.runId, $summary.migrationVersion, $summary.authMode, $summary.dbLifecycle, $summary.secretAclOk)
$commitShort = if ($summary.commit) { $summary.commit.Substring(0, [Math]::Min(12, $summary.commit.Length)) } else { "unknown" }
Write-Output ("Worktree      : {0} ({1})" -f $summary.worktree, $commitShort)
Write-Output ("PostgreSQL 19 : {0} (127.0.0.1:{1}, vol={2}) | state={3} | ready={4} | FORCE RLS={5}/{6}" -f $summary.postgres.containerName, $summary.postgres.hostPort, $summary.postgres.volumeName, $summary.postgres.state, $summary.postgres.ready, $summary.forceRlsTables, $summary.totalTables)
Write-Output ("Storage Root  : {0}" -f $summary.storageRoot)
Write-Output ("Inference     : 127.0.0.1:8090 | status={0} | device={1} | bundleVerified={2} | cudaBusy={3}" -f $summary.inference.status, $summary.inference.torchDevice, $summary.inference.bundleVerified, $summary.inference.cudaBusy)
if ($simulatorEnabled) {
    Write-Output ("Simulator     : 127.0.0.1:8091 | status={0} | activeSlots={1}" -f $summary.simulator.status, $summary.simulator.activeSlots)
} else {
    Write-Output "Simulator     : DISABLED (optional; pass -EnableSimulator to launch 127.0.0.1:8091)"
}
Write-Output ("Backend       : 127.0.0.1:8081 | health={0} | readiness={1}" -f $summary.backend.health, $summary.backend.readiness)
Write-Output ("Frontend      : {0} | reachable={1} | proxyHealth={2}" -f $summary.frontend.url, $summary.frontend.reachable, $summary.frontend.proxyHealth)
foreach ($p in $procStatuses) {
    Write-Output ("Process [{0}] : PID={1} alive={2} owned={3} ({4})" -f $p.role, $p.pid, $p.alive, $p.owned, $p.note)
}
if ($summary.warnings.Count -gt 0) {
    foreach ($w in $summary.warnings) { Write-Warning $w }
}
