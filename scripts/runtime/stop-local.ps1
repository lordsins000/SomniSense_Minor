[CmdletBinding()]
param(
    [ValidateSet("uat", "smoke", "local")][string]$Mode = "uat",
    [string]$RuntimeRoot = "",
    [int]$GraceSeconds = 12,
    [switch]$ForceEmergency
)

$ErrorActionPreference = "Stop"
Import-Module -Force (Join-Path $PSScriptRoot "RuntimeCommon.psm1")

$repoRoot = Resolve-RepoRoot
$effectiveRuntimeRoot = Get-DefaultRuntimeRoot -Override $RuntimeRoot -RepoRoot $repoRoot -Mode $Mode
$statePath = Get-RuntimeStatePath -RuntimeRoot $effectiveRuntimeRoot
$state = Read-RuntimeState -RuntimeRoot $effectiveRuntimeRoot

if (-not $state) {
    Write-Output "stop-local ($Mode): No active runtime state at $statePath; nothing to stop."
    exit 0
}

$stateMode = if ($state.PSObject.Properties.Name -contains "mode") { [string]$state.mode } else { $Mode }
if ($PSBoundParameters.ContainsKey("Mode") -and $stateMode -ne $Mode) {
    throw (New-RuntimeFailure -Category "OWNERSHIP_MISMATCH" -Message "Requested -Mode $Mode does not match recorded runtime state mode '$stateMode' at $statePath; aborting.")
}
$isPersistentState = ($stateMode -in @("uat", "local"))
Write-Output ("Stopping {0} runtime session {1} (ForceEmergency={2})..." -f $stateMode.ToUpper(), $state.runId, $ForceEmergency.IsPresent)

# OPS-01: Strict graceful shutdown order: stateless UI -> gateway -> optional simulator -> inference
# Database lifecycle action and ephemeral secret deletion run ONLY if ALL owned processes stop cleanly.
$stopErrors = New-Object System.Collections.Generic.List[string]
$order = @("frontend", "backend", "simulator", "inference", "frontend-launcher", "backend-launcher", "simulator-launcher", "inference-launcher")
$orderedProcs = @()
foreach ($role in $order) {
    $orderedProcs += @($state.processes | Where-Object { $_.role -eq $role })
}
$orderedProcs += @($state.processes | Where-Object { $_.role -notin $order })

foreach ($p in $orderedProcs) {
    if (-not $p) { continue }
    $res = Stop-OwnedProcessGracefully -RecordedProcess $p -GraceSeconds $GraceSeconds -ForceEmergency:$ForceEmergency
    if ($res.Stopped) {
        Write-Output ("  [{0}] PID {1}: stopped ({2})." -f $p.role, $p.pid, $res.Method)
    } else {
        Write-Warning ("  [{0}] PID {1}: {2} - {3}" -f $p.role, $p.pid, $res.Method, $res.Reason)
        $stopErrors.Add("[$($res.Method)] $($p.role) PID $($p.pid): $($res.Reason)")
    }
}

# CRITICAL SAFETY INVARIANT (OPS-01):
# If ANY owned process failed to exit or failed ownership check, ABORT database teardown AND keep secrets + state!
if ($stopErrors.Count -gt 0) {
    Write-Warning "ABORTED database stop/removal, storage action, and secret cleanup because one or more owned processes could not be confirmed stopped."
    Write-Warning "Runtime state, database, stored files, and transient secrets were PRESERVED for safe recovery."
    Write-Warning "Inspect remaining PIDs above; stop them cleanly or explicitly re-run with -ForceEmergency (which still preserves persistent UAT/local data)."
    throw (New-RuntimeFailure -Category "STOP_ABORTED_PROCESS_ALIVE" -Message ($stopErrors -join "; "))
}

# Step 6: Perform mode-appropriate PostgreSQL container lifecycle operation
# - uat mode   : docker stop ONLY (NEVER removes container, volume, or app_storage!)
# - smoke mode : docker rm -f -v ONLY on verified owned disposable container (NEVER touches :5434/:5435/:8088)
$smokeContainerRemovedCleanly = ($stateMode -eq "smoke" -and (-not $ForceEmergency) -and (-not ($state.container -and $state.container.id)))
if ($state.container -and $state.container.id) {
    $cid = [string]$state.container.id
    $cPort = [int]$state.container.hostPort
    if (Test-ProtectedPort -Port $cPort) {
        throw (New-RuntimeFailure -Category "STOP_ABORTED_PROTECTED_PORT" -Message "Refusing container action on protected port $cPort.")
    }
    $prevEap = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    $liveId = (& docker inspect --format "{{.Id}}" $cid 2>$null | Out-String).Trim()
    $inspectExit = $LASTEXITCODE
    $ErrorActionPreference = $prevEap
    if ($inspectExit -ne 0 -or [string]::IsNullOrWhiteSpace($liveId)) {
        Write-Output ("  [postgres] Container {0}: already removed." -f $state.container.name)
        if ($stateMode -eq "smoke" -and (-not $ForceEmergency)) {
            $smokeContainerRemovedCleanly = $true
        }
    } else {
        $labelsJson = (& docker inspect --format "{{json .Config.Labels}}" $cid 2>$null | Out-String).Trim()
        $labelsObj = if ($labelsJson) { $labelsJson | ConvertFrom-Json } else { $null }
        $liveMode = if ($labelsObj -and ($labelsObj.PSObject.Properties.Name -contains "somnisense.runtime.mode")) { [string]$labelsObj."somnisense.runtime.mode" } else { "" }
        $liveRunId = if ($labelsObj -and ($labelsObj.PSObject.Properties.Name -contains "somnisense.runtime.run_id")) { [string]$labelsObj."somnisense.runtime.run_id" } else { "" }
        if ($liveId -ne $cid) {
            throw (New-RuntimeFailure -Category "OWNERSHIP_MISMATCH" -Message "Container ID mismatch for $cid; aborting.")
        }
        if ($isPersistentState) {
            if ($liveMode -ne $stateMode) {
                throw (New-RuntimeFailure -Category "OWNERSHIP_MISMATCH" -Message "Container mode mismatch ('$liveMode' vs '$stateMode'); aborting.")
            }
            $cStatus = (& docker inspect --format "{{.State.Status}}" $cid 2>$null | Out-String).Trim()
            if ($cStatus -eq "running") {
                & docker stop -t 15 $cid | Out-Null
                if ($LASTEXITCODE -ne 0) {
                    throw (New-RuntimeFailure -Category "STOP_ABORTED_DOCKER_ERROR" -Message "Failed stopping persistent $stateMode container $($state.container.name) (exit=$LASTEXITCODE); secrets and state preserved.")
                }
                Write-Output ("  [postgres] Stopped persistent {0} container {1} (volume {2} and data PRESERVED)." -f $stateMode.ToUpper(), $state.container.name, $state.container.volumeName)
            } else {
                Write-Output ("  [postgres] Persistent {0} container {1}: already stopped (data PRESERVED)." -f $stateMode.ToUpper(), $state.container.name)
            }
        } else {
            # Disposable smoke mode: refuse forced DB deletion on emergency stop or run_id mismatch
            if ($ForceEmergency) {
                & docker stop -t 15 $cid | Out-Null
                if ($LASTEXITCODE -ne 0) {
                    throw (New-RuntimeFailure -Category "STOP_ABORTED_DOCKER_ERROR" -Message "Failed stopping disposable container $($state.container.name) (exit=$LASTEXITCODE); secrets and state preserved.")
                }
                Write-Warning ("  [postgres] Emergency stop: stopped (did NOT remove) disposable container {0} to preserve forensic state." -f $state.container.name)
            } elseif ($liveRunId -eq [string]$state.runId) {
                & docker rm -f -v $cid | Out-Null
                if ($LASTEXITCODE -ne 0) {
                    throw (New-RuntimeFailure -Category "STOP_ABORTED_DOCKER_ERROR" -Message "Failed removing disposable container $($state.container.name) (exit=$LASTEXITCODE); secrets and state preserved.")
                }
                $smokeContainerRemovedCleanly = $true
                Write-Output ("  [postgres] Removed disposable smoke container {0} (port {1})." -f $state.container.name, $cPort)
            } else {
                throw (New-RuntimeFailure -Category "OWNERSHIP_MISMATCH" -Message "Refusing to remove container ${cid}: run_id label mismatch ($liveRunId vs $($state.runId)).")
            }
        }
    }
}

# Step 6b: In normal disposable smoke shutdown ONLY, remove exact owned data\smoke_runtime\r\<8hex> directory.
# Never runs in uat mode, on failed shutdown, or with -ForceEmergency.
if ($stateMode -eq "smoke" -and $state.storageRoot) {
    if ($ForceEmergency) {
        Write-Warning ("  [storage] Emergency stop preserved disposable smoke storage at {0} for inspection." -f $state.storageRoot)
    } elseif ($smokeContainerRemovedCleanly -and $stopErrors.Count -eq 0 -and $state.container -and (-not [string]::IsNullOrWhiteSpace([string]$state.container.dbName))) {
        $expectedSmokeDb = [string]$state.container.dbName
        $expectedSmokeContainer = if ($state.container.name) { [string]$state.container.name } else { "" }
        $cleanupRes = Remove-DisposableSmokeStorage `
            -StorageRoot ([string]$state.storageRoot) `
            -ExpectedRuntimeRoot $effectiveRuntimeRoot `
            -RepoRoot $repoRoot `
            -ExpectedDbName $expectedSmokeDb `
            -ExpectedContainerName $expectedSmokeContainer
        if ($cleanupRes.Removed) {
            Write-Output ("  [storage] Removed disposable smoke storage {0}." -f $cleanupRes.Path)
        } elseif ($cleanupRes.AlreadyAbsent) {
            Write-Output ("  [storage] Disposable smoke storage {0}: already removed." -f $cleanupRes.Path)
        }
    } else {
        Write-Warning ("  [storage] Preserved disposable smoke storage at {0} because container teardown or ownership metadata was not confirmed." -f $state.storageRoot)
    }
}

# Step 7: Remove ONLY per-run ephemeral secrets AFTER all owned processes confirmed exited
# (Persistent UAT DB credentials uat-db-credentials.json are preserved for restart.)
if ($state.secretsFile -and (Test-Path -LiteralPath $state.secretsFile)) {
    if (-not $ForceEmergency -or $isPersistentState) {
        Remove-Item -LiteralPath $state.secretsFile -Force -ErrorAction SilentlyContinue
        Write-Output "  [secrets] Cleaned per-run ephemeral secrets file."
    } else {
        Write-Warning "  [secrets] Emergency stop preserved ephemeral smoke secrets file for inspection."
    }
}

# Step 8: Archive state & verify port closure
$archivePath = Join-Path $effectiveRuntimeRoot "state\last-stopped-state.json"
Move-Item -LiteralPath $statePath -Destination $archivePath -Force

$checkPorts = if ($state.simulatorEnabled) { @(5173, 8081, 8090, 8091) } else { @(5173, 8081, 8090) }
Start-Sleep -Milliseconds 300
$stillListening = @(Get-ListeningPortOwners -Ports $checkPorts)
if ($stillListening.Count -gt 0) {
    $desc = ($stillListening | ForEach-Object { "$($_.Port):PID $($_.Pid)" }) -join ", "
    Write-Warning "Ports still releasing or externally occupied: $desc"
}

if ($isPersistentState) {
    Write-Output ("Persistent {0} session {1} stopped cleanly. Database volume ({2}), uploaded files ({3}), DB credentials, and logs were PRESERVED." -f $stateMode.ToUpper(), $state.runId, $state.container.volumeName, $state.storageRoot)
} else {
    Write-Output ("Disposable smoke session {0} stopped cleanly. Logs preserved under {1}." -f $state.runId, $effectiveRuntimeRoot)
}
exit 0
