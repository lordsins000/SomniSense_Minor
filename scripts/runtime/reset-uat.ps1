<#
.SYNOPSIS
    Deliberate reset of ONLY the persistent local UAT database, Docker volume, and UAT app_storage.
.NOTES
    Never runs automatically during ordinary shutdown. Never touches :5434, :5435, :8088, I:, or model bundles.
#>
[CmdletBinding()]
param(
    [string]$RuntimeRoot = "",
    [Parameter(Mandatory = $true)][string]$ConfirmReset
)

$ErrorActionPreference = "Stop"
Import-Module -Force (Join-Path $PSScriptRoot "RuntimeCommon.psm1")

if ($ConfirmReset -ne "YES_DELETE_PERSISTENT_UAT_DATA") {
    throw (New-RuntimeFailure -Category "RESET_REFUSED" -Message "Reset requires exact confirmation: -ConfirmReset YES_DELETE_PERSISTENT_UAT_DATA")
}

$repoRoot = Resolve-RepoRoot
$effectiveRuntimeRoot = Get-DefaultRuntimeRoot -Override $RuntimeRoot -RepoRoot $repoRoot -Mode "uat"
$state = Read-RuntimeState -RuntimeRoot $effectiveRuntimeRoot
if ($state) {
    foreach ($p in @($state.processes)) {
        $w = Get-CimInstance Win32_Process -Filter "ProcessId=$($p.pid)" -ErrorAction SilentlyContinue
        if ((Test-OwnedProcessMatch -RecordedProcess $p -LiveWmiProcess $w).Owned) {
            throw (New-RuntimeFailure -Category "RESET_REFUSED" -Message "Refusing reset while UAT process $($p.role) (PID $($p.pid)) is active. Run stop-local.ps1 -Mode uat first.")
        }
    }
}

$containerName = "somnisense-uat-pg19"
$volumeName = "somnisense_uat_pgdata"
$cStatusLive = (& docker inspect --format "{{.State.Status}}" $containerName 2>$null | Out-String).Trim()
if ($LASTEXITCODE -eq 0 -and $cStatusLive -eq "running") {
    throw (New-RuntimeFailure -Category "RESET_REFUSED" -Message "Refusing reset while persistent UAT container $containerName is running. Run stop-local.ps1 -Mode uat first.")
}
$activeListeners = @(Get-ListeningPortOwners -Ports @(5173, 8081, 8090, 8091))
if ($activeListeners.Count -gt 0) {
    $desc = ($activeListeners | ForEach-Object { "$($_.Port):PID $($_.Pid)" }) -join ", "
    throw (New-RuntimeFailure -Category "RESET_REFUSED" -Message "Refusing reset while local application ports are occupied ($desc). Stop UAT services first.")
}
$cid = (& docker ps -a --filter "name=^/${containerName}$" --format "{{.ID}}" 2>$null | Out-String).Trim()
if ($cid) {
    $labelsJson = (& docker inspect --format "{{json .Config.Labels}}" $cid 2>$null | Out-String).Trim()
    $labelsObj = if ($labelsJson) { $labelsJson | ConvertFrom-Json } else { $null }
    $modeLabel = if ($labelsObj -and ($labelsObj.PSObject.Properties.Name -contains "somnisense.runtime.mode")) { [string]$labelsObj."somnisense.runtime.mode" } else { "" }
    if ($modeLabel -ne "uat") {
        throw (New-RuntimeFailure -Category "OWNERSHIP_MISMATCH" -Message "Container $containerName does not carry label somnisense.runtime.mode=uat; aborting reset.")
    }
    & docker rm -f $cid | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw (New-RuntimeFailure -Category "RESET_FAILED" -Message "Failed removing container $containerName (exit=$LASTEXITCODE); volume and storage were NOT deleted.")
    }
    Write-Output "Removed persistent UAT container $containerName."
}

$volExists = (& docker volume ls --filter "name=^${volumeName}$" --format "{{.Name}}" 2>$null | Out-String).Trim()
if ($volExists -eq $volumeName) {
    & docker volume rm $volumeName | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw (New-RuntimeFailure -Category "RESET_FAILED" -Message "Failed removing Docker volume $volumeName (exit=$LASTEXITCODE); storage and credentials were NOT deleted.")
    }
    Write-Output "Removed persistent UAT Docker volume $volumeName."
}

$storageRoot = Join-Path $effectiveRuntimeRoot "app_storage"
if (Test-Path -LiteralPath $storageRoot) {
    $safeStorage = Resolve-ApprovedLocalPath -CandidatePath $storageRoot -RepoRoot $repoRoot -Label "UatStorageRoot"
    [void](Test-StorageOwnershipMarker -StorageRoot $safeStorage -ExpectedMode "persistent-uat" -ExpectedDbName "somnisense_uat_db" -ExpectedVolumeName $volumeName)
    Remove-Item -LiteralPath $safeStorage -Recurse -Force
    Write-Output "Removed persistent UAT storage directory $safeStorage."
}

$uatCredFile = Join-Path $effectiveRuntimeRoot "state\uat-db-credentials.json"
if (Test-Path -LiteralPath $uatCredFile) {
    Remove-Item -LiteralPath $uatCredFile -Force
    Write-Output "Removed persistent UAT DB credentials file."
}

$statePath = Get-RuntimeStatePath -RuntimeRoot $effectiveRuntimeRoot
if (Test-Path -LiteralPath $statePath) {
    Remove-Item -LiteralPath $statePath -Force
}

Write-Output "Persistent UAT environment reset complete. Logs under $effectiveRuntimeRoot\logs\ were preserved."
exit 0
