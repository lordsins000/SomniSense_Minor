[CmdletBinding()]
param(
    [ValidateSet("uat", "smoke", "local")][string]$Mode = "uat",
    [ValidateSet("local-dev", "oidc")][string]$AuthMode = "local-dev",
    [int]$UatDbPort = 5440,
    [int]$LocalDbPort = 5442,
    [string]$RuntimeRoot = "",
    [string]$BundlesRoot = "",
    [string]$BundleId = "P6B_Hardened6B_DualPath_PlattCal_v1",
    [switch]$EnableSimulator,
    [switch]$RebuildBackend,
    [switch]$StrictRamCheck,
    [switch]$SkipBundleHashes
)

$ErrorActionPreference = "Stop"
Import-Module -Force (Join-Path $PSScriptRoot "RuntimeCommon.psm1")

# MODEL-01: Hash verification bypass is prohibited in acceptance / local UAT / smoke modes.
if ($SkipBundleHashes) {
    throw (New-RuntimeFailure -Category "MODEL_INTEGRITY_BYPASS_FORBIDDEN" -Message "-SkipBundleHashes is prohibited. Full bundle, artifact, and calibrator SHA-256 verification is mandatory.")
}

$repoRoot = Resolve-RepoRoot
$effectiveRuntimeRoot = Get-DefaultRuntimeRoot -Override $RuntimeRoot -RepoRoot $repoRoot -Mode $Mode
$effectiveBundlesRoot = Get-DefaultBundlesRoot -Override $BundlesRoot -RepoRoot $repoRoot

$isPersistentMode = ($Mode -in @("uat", "local"))
$persistentDbPort = if ($Mode -eq "local") { $LocalDbPort } else { $UatDbPort }
if ($isPersistentMode -and (Test-ProtectedPort -Port $persistentDbPort)) {
    throw (New-RuntimeFailure -Category "PORT_CONFLICT" -Message "Refusing to use protected database port $persistentDbPort for persistent $Mode mode.")
}
if ($Mode -eq "local" -and $LocalDbPort -eq $UatDbPort) {
    throw (New-RuntimeFailure -Category "PORT_CONFLICT" -Message "Refusing to reuse UAT database port $UatDbPort for isolated persistent local mode.")
}
if ($Mode -eq "uat" -and $UatDbPort -eq $LocalDbPort) {
    throw (New-RuntimeFailure -Category "PORT_CONFLICT" -Message "Refusing to reuse local database port $LocalDbPort for persistent UAT mode.")
}

$requiredPorts = if ($EnableSimulator) { @(8090, 8091, 8081, 5173) } else { @(8090, 8081, 5173) }

function Clear-SensitiveRuntimeEnv {
    Remove-Item `
        Env:PGPASSWORD, `
        Env:POSTGRES_PASSWORD, `
        Env:SOMNISENSE_DB_HOST, `
        Env:SOMNISENSE_DB_PORT, `
        Env:SOMNISENSE_DB_NAME, `
        Env:SOMNISENSE_APP_USER, `
        Env:SOMNISENSE_MIGRATOR_PASSWORD, `
        Env:SOMNISENSE_APP_PASSWORD, `
        Env:SOMNISENSE_LOCAL_JWT_SECRET, `
        Env:SOMNISENSE_INTERNAL_SERVICE_TOKEN, `
        Env:SOMNISENSE_SIMULATOR_SERVICE_TOKEN, `
        Env:SOMNISENSE_OIDC_CLIENT_SECRET, `
        Env:SOMNISENSE_OIDC_CLIENT_ID, `
        Env:OIDC_ISSUER_URI, `
        Env:SOMNISENSE_OIDC_EXPECTED_AUDIENCE, `
        Env:SOMNISENSE_INFERENCE_ENABLED, `
        Env:SOMNISENSE_SIMULATOR_ENABLED, `
        Env:SOMNISENSE_OIDC_ENABLED, `
        Env:VITE_AUTH_MODE `
        -ErrorAction SilentlyContinue
}

function Add-TrackedProcess {
    param(
        [System.Collections.Generic.List[object]]$List,
        [string]$Role,
        [System.Diagnostics.Process]$ProcessObj,
        [string]$CommandLineFragment,
        [string]$StdoutLog,
        [string]$StderrLog,
        [bool]$CreatedNewProcessGroup = $false
    )
    $children = @(Get-CimInstance Win32_Process -Filter "ParentProcessId=$($ProcessObj.Id)" -ErrorAction SilentlyContinue)
    $hasMatchingChild = $false
    foreach ($ch in $children) {
        if ($ch.CommandLine -like "*$CommandLineFragment*") {
            $hasMatchingChild = $true
            $chStart = ([DateTime]$ch.CreationDate).ToUniversalTime().ToString("o")
            $List.Add([pscustomobject]@{
                role                   = $Role
                pid                    = [int]$ch.ProcessId
                processName            = [string]$ch.Name
                processStartTimeUtc    = $chStart
                commandLineFragment    = $CommandLineFragment
                stdoutLog              = $StdoutLog
                stderrLog              = $StderrLog
                createdNewProcessGroup = $CreatedNewProcessGroup
                processGroupId         = [int]$ProcessObj.Id
            })
        }
    }
    if (-not $ProcessObj.HasExited) {
        $pWmi = Get-CimInstance Win32_Process -Filter "ProcessId=$($ProcessObj.Id)" -ErrorAction SilentlyContinue
        $pStart = if ($pWmi) { ([DateTime]$pWmi.CreationDate).ToUniversalTime().ToString("o") } else { $ProcessObj.StartTime.ToUniversalTime().ToString("o") }
        $List.Add([pscustomobject]@{
            role                   = if ($hasMatchingChild) { "$Role-launcher" } else { $Role }
            pid                    = [int]$ProcessObj.Id
            processName            = [string]$ProcessObj.ProcessName
            processStartTimeUtc    = $pStart
            commandLineFragment    = $CommandLineFragment
            stdoutLog              = $StdoutLog
            stderrLog              = $StderrLog
            createdNewProcessGroup = $CreatedNewProcessGroup
            processGroupId         = [int]$ProcessObj.Id
        })
    }
}

# Capture caller-provided OIDC vars BEFORE clearing env for non-OIDC processes
$callerOidcIssuer = ([string]$env:OIDC_ISSUER_URI).TrimEnd('/')
$callerOidcClientId = [string]$env:SOMNISENSE_OIDC_CLIENT_ID
$callerOidcClientSecret = [string]$env:SOMNISENSE_OIDC_CLIENT_SECRET
$callerOidcAudience = if ($env:SOMNISENSE_OIDC_EXPECTED_AUDIENCE) { [string]$env:SOMNISENSE_OIDC_EXPECTED_AUDIENCE } else { "somnisense-advanced-api" }
function Restore-CallerOidcEnv {
    if ($callerOidcIssuer) { $env:OIDC_ISSUER_URI = $callerOidcIssuer }
    if ($callerOidcClientId) { $env:SOMNISENSE_OIDC_CLIENT_ID = $callerOidcClientId }
    if ($callerOidcClientSecret) { $env:SOMNISENSE_OIDC_CLIENT_SECRET = $callerOidcClientSecret }
    if ($env:OIDC_ISSUER_URI) { $env:SOMNISENSE_OIDC_EXPECTED_AUDIENCE = $callerOidcAudience }
}

if ($AuthMode -eq "oidc") {
    if ([string]::IsNullOrWhiteSpace($callerOidcIssuer) -or [string]::IsNullOrWhiteSpace($callerOidcClientId) -or [string]::IsNullOrWhiteSpace($callerOidcClientSecret)) {
        throw (New-RuntimeFailure -Category "AUTH_CONFIG_ERROR" -Message "AuthMode 'oidc' requires dot-sourced Keycloak oidc-test environment variables (OIDC_ISSUER_URI, SOMNISENSE_OIDC_CLIENT_ID, SOMNISENSE_OIDC_CLIENT_SECRET). See docs/engineering/KEYCLOAK_LOCAL_OIDC_RUNBOOK.md.")
    }
    try {
        $disc = Invoke-RestMethod -Uri "$callerOidcIssuer/.well-known/openid-configuration" -TimeoutSec 5 -ErrorAction Stop
        if (-not $disc.issuer) { throw "Discovery missing issuer." }
    } catch {
        throw (New-RuntimeFailure -Category "AUTH_CONFIG_ERROR" -Message "Keycloak OIDC discovery failed at $callerOidcIssuer/.well-known/openid-configuration: $($_.Exception.Message)")
    }
}

# 1. Prevent duplicate concurrent launch if an existing managed session still has live owned resources
$existingState = Read-RuntimeState -RuntimeRoot $effectiveRuntimeRoot
if ($existingState) {
    $anyLive = $false
    foreach ($ep in @($existingState.processes)) {
        $w = Get-CimInstance Win32_Process -Filter "ProcessId=$($ep.pid)" -ErrorAction SilentlyContinue
        if ((Test-OwnedProcessMatch -RecordedProcess $ep -LiveWmiProcess $w).Owned) { $anyLive = $true; break }
    }
    if (-not $anyLive -and $existingState.container -and $existingState.container.id -and $existingState.mode -eq "smoke") {
        $cs = & docker inspect --format "{{.State.Status}}" $existingState.container.id 2>$null
        if ($LASTEXITCODE -eq 0 -and $cs -and $cs.Trim() -eq "running") { $anyLive = $true }
    }
    if ($anyLive) {
        throw (New-RuntimeFailure -Category "PORT_CONFLICT" -Message "Existing $Mode runtime session $($existingState.runId) is still active. Run status-local.ps1 -Mode $Mode or stop-local.ps1 -Mode $Mode first.")
    }
    # Abnormal-termination stale state cleanup: archive stale state WITHOUT deleting DB or app_storage!
    $staleArchive = Join-Path $effectiveRuntimeRoot "state\stale-recovered-state.json"
    Move-Item -LiteralPath (Get-RuntimeStatePath -RuntimeRoot $effectiveRuntimeRoot) -Destination $staleArchive -Force
    Write-Warning "Recovered stale runtime state from previous abnormal stop (archived to $staleArchive). Persistent DB and storage preserved."
}

# 2. Dependency verification (simulator venv/assets are NOT required unless -EnableSimulator is passed)
$requiredRepoFiles = @(
    "docker-compose.yml",
    "infra\postgres\init\01_init_roles.sh",
    "backend\pom.xml",
    "frontend\package.json",
    "inference_service\pyproject.toml"
)
if ($EnableSimulator) {
    $requiredRepoFiles += "simulator_service\pyproject.toml"
}
foreach ($rel in $requiredRepoFiles) {
    $full = Join-Path $repoRoot $rel
    if (-not (Test-Path -LiteralPath $full)) {
        throw (New-RuntimeFailure -Category "MISSING_DEPENDENCY" -Message "Missing repository asset: $full")
    }
}

foreach ($cmdName in @("java", "javac", "docker", "node")) {
    if (-not (Get-Command $cmdName -ErrorAction SilentlyContinue)) {
        throw (New-RuntimeFailure -Category "MISSING_DEPENDENCY" -Message "Required executable '$cmdName' was not found on PATH.")
    }
}

& docker info --format "{{.ServerVersion}}" 2>$null | Out-Null
if ($LASTEXITCODE -ne 0) {
    throw (New-RuntimeFailure -Category "MISSING_DEPENDENCY" -Message "Docker Desktop daemon is not running or inaccessible.")
}

$infPython = Join-Path $repoRoot "inference_service\.venv\Scripts\python.exe"
$simPython = Join-Path $repoRoot "simulator_service\.venv\Scripts\python.exe"
$viteJs = Join-Path $repoRoot "frontend\node_modules\vite\bin\vite.js"
if (-not (Test-Path -LiteralPath $infPython)) {
    throw (New-RuntimeFailure -Category "MISSING_DEPENDENCY" -Message "Missing inference_service virtualenv ($infPython). Run 'uv sync --frozen --offline' in inference_service/.")
}
if ($EnableSimulator -and (-not (Test-Path -LiteralPath $simPython))) {
    throw (New-RuntimeFailure -Category "MISSING_DEPENDENCY" -Message "Missing simulator_service virtualenv ($simPython). Omit -EnableSimulator for normal Release 1 startup.")
}
if (-not (Test-Path -LiteralPath $viteJs)) {
    throw (New-RuntimeFailure -Category "MISSING_DEPENDENCY" -Message "Missing frontend dependencies ($viteJs). Run 'npm ci' in frontend/.")
}

# 3. Resource preflight
$preflight = Test-ResourcePreflight -RepoRoot $repoRoot -RuntimeRoot $effectiveRuntimeRoot -StrictRamCheck:$StrictRamCheck
$warnings = New-Object System.Collections.Generic.List[string]
foreach ($w in $preflight.Warnings) {
    Write-Warning $w
    $warnings.Add($w)
}

# 4. Port preflight (refuse to kill unknown listeners; never touch :5434, :5435, :8088)
Assert-PortsAvailable -Ports $requiredPorts

# 5. Mandatory full bundle, artifact, and V6 calibrator hash verification
$bundleInfo = Test-ModelBundleIntegrity -BundlesRoot $effectiveBundlesRoot -BundleId $BundleId

# 6. CUDA probe
$cudaProbe = (& $infPython -c "import torch, json; print(json.dumps({'available': bool(torch.cuda.is_available()), 'version': torch.__version__, 'device': torch.cuda.get_device_name(0) if torch.cuda.is_available() else 'cpu'}))" 2>&1 | Select-Object -Last 1)
try {
    $cudaJson = $cudaProbe | ConvertFrom-Json
    $gpuSummary = if ($cudaJson.available) { "cuda ($($cudaJson.device), torch $($cudaJson.version))" } else { "cpu (CUDA unavailable; using CPU fallback)" }
} catch {
    $gpuSummary = "unknown ($cudaProbe)"
    $warnings.Add("Could not parse PyTorch CUDA probe output.")
}

# 7. Discover expected Flyway migration set dynamically
$migrationDir = Join-Path $repoRoot "backend\src\main\resources\db\migration"
$migrationFiles = @(Get-ChildItem -LiteralPath $migrationDir -Filter "V*.sql" -File | Sort-Object {
    if ($_.Name -match '^V(\d+)__') { [int]$matches[1] } else { 9999 }
})
if ($migrationFiles.Count -eq 0) {
    throw (New-RuntimeFailure -Category "DATABASE_STARTUP_ERROR" -Message "No Flyway V*.sql migration files found in $migrationDir.")
}
$expectedMigCount = $migrationFiles.Count
$expectedMaxVersion = if ($migrationFiles[-1].Name -match '^V(\d+)__') { $matches[1] } else { "$expectedMigCount" }

# 8. Ensure backend classes & offline classpath
$stateDir = Join-Path $effectiveRuntimeRoot "state"
$cpFile = Join-Path $stateDir "backend-cp.txt"
$targetClasses = Join-Path $repoRoot "backend\target\classes"
New-Item -ItemType Directory -Force -Path $stateDir | Out-Null
if ($RebuildBackend -or (-not (Test-Path -LiteralPath $targetClasses)) -or (-not (Test-Path -LiteralPath $cpFile))) {
    $mvnBin = Join-Path $repoRoot "backend\mvnw.cmd"
    if (-not (Test-Path -LiteralPath $mvnBin)) {
        $mvnCmd = Get-Command mvn -ErrorAction SilentlyContinue
        if ($mvnCmd) { $mvnBin = $mvnCmd.Source }
    }
    if (-not (Test-Path -LiteralPath $mvnBin)) {
        throw (New-RuntimeFailure -Category "MISSING_DEPENDENCY" -Message "Neither backend\mvnw.cmd nor Maven (mvn) was found.")
    }
    Write-Output "Preparing backend classes and offline classpath..."
    & $mvnBin -o -f (Join-Path $repoRoot "backend\pom.xml") test-compile dependency:build-classpath "-Dmdep.outputFile=$cpFile" -q
    if ($LASTEXITCODE -ne 0) {
        throw (New-RuntimeFailure -Category "MISSING_DEPENDENCY" -Message "Offline Maven test-compile / classpath resolution failed with exit code $LASTEXITCODE.")
    }
}

# 9. Prepare per-run ID, storage separation (persistent UAT / persistent local vs disposable smoke), and ACL-protected secrets
$runId = "$Mode-" + (Get-Date).ToUniversalTime().ToString("yyyyMMdd-HHmmss") + "-" + ([guid]::NewGuid().ToString("N").Substring(0, 6))
$logsDir = Join-Path $effectiveRuntimeRoot "logs\$runId"
if ($Mode -eq "uat") {
    $storageRoot = Join-Path $effectiveRuntimeRoot "app_storage"
    $dbName = "somnisense_uat_db"
    $containerName = "somnisense-uat-pg19"
    $volumeName = "somnisense_uat_pgdata"
    $storageModeTag = "persistent-uat"
} elseif ($Mode -eq "local") {
    $storageRoot = Join-Path $effectiveRuntimeRoot "app_storage"
    $dbName = "somnisense_local_db"
    $containerName = "somnisense-local-pg19"
    $volumeName = "somnisense_local_pgdata"
    $storageModeTag = "persistent-local"
} else {
    $smokeShort = [guid]::NewGuid().ToString("N").Substring(0, 8)
    $storageRoot = Join-Path $effectiveRuntimeRoot "r\$smokeShort"
    $dbName = "somnisense_smoke_$($runId -replace '-','_')"
    $containerName = "somnisense-smoke-pg19-$runId"
    $volumeName = ""
    $storageModeTag = "disposable-smoke"
}
New-Item -ItemType Directory -Force -Path $logsDir, $storageRoot | Out-Null
$storageReparse = Test-ReparsePointInPath -FullPath $storageRoot
if ($storageReparse) {
    throw (New-RuntimeFailure -Category "INVALID_PATH" -Message "Storage root contains unsafe reparse point / symlink / junction at: $storageReparse")
}

# Validate storage ownership marker BEFORE starting DB or attaching app
[void](Test-StorageOwnershipMarker -StorageRoot $storageRoot -ExpectedMode $storageModeTag -ExpectedDbName $dbName -ExpectedVolumeName $volumeName)

$persistentCredFile = if ($isPersistentMode) { Join-Path $stateDir "$Mode-db-credentials.json" } else { $null }
if ($isPersistentMode -and (Test-Path -LiteralPath $persistentCredFile)) {
    if (-not (Test-ProtectedSecretFileAcl -Path $persistentCredFile)) {
        throw (New-RuntimeFailure -Category "SECRET_ACL_ERROR" -Message "Existing $Mode DB credentials file failed ACL check: $persistentCredFile")
    }
    $persistedCreds = Get-Content -LiteralPath $persistentCredFile -Raw -Encoding UTF8 | ConvertFrom-Json
    $pgAdminPwd = [string]$persistedCreds.PG_ADMIN
    $pgMigPwd = [string]$persistedCreds.PG_MIG
    $pgAppPwd = [string]$persistedCreds.PG_APP
} else {
    $pgAdminPwd = New-HexSecret -Bytes 20
    $pgMigPwd = New-HexSecret -Bytes 20
    $pgAppPwd = New-HexSecret -Bytes 20
    if ($isPersistentMode) {
        $persistedCredJson = @{ PG_ADMIN = $pgAdminPwd; PG_MIG = $pgMigPwd; PG_APP = $pgAppPwd } | ConvertTo-Json
        Write-ProtectedSecretFile -Path $persistentCredFile -Content $persistedCredJson
    }
}

$tokInf = New-HexSecret -Bytes 24
$tokSim = if ($EnableSimulator) { New-HexSecret -Bytes 24 } else { $null }
$jwtSec = New-HexSecret -Bytes 32

$secretsFile = Join-Path $stateDir "secrets-$runId.json"
$secretsMap = @{
    TOK_INF = $tokInf
    JWT_SEC = $jwtSec
}
if ($Mode -eq "smoke") {
    $secretsMap["PG_ADMIN"] = $pgAdminPwd
    $secretsMap["PG_MIG"] = $pgMigPwd
    $secretsMap["PG_APP"] = $pgAppPwd
}
if ($EnableSimulator) {
    $secretsMap["TOK_SIM"] = $tokSim
}
# SEC-01: Apply restrictive Windows ACL (current user + SYSTEM only)
Write-ProtectedSecretFile -Path $secretsFile -Content ($secretsMap | ConvertTo-Json)

$repoCommit = (& git -C $repoRoot rev-parse HEAD 2>$null | Out-String).Trim()
$trackedProcesses = New-Object System.Collections.Generic.List[object]
$startedHandles = New-Object System.Collections.Generic.List[object]
$containerId = $null
$pgPort = 0
$verifiedMigCount = 0
$verifiedForceRls = 0
$verifiedTotalTables = 0
$createdNewContainer = $false

function Save-CurrentRuntimeState {
    $st = [pscustomobject]@{
        runId            = $runId
        mode             = $Mode
        dbLifecycle      = if ($isPersistentMode) { "PERSISTENT" } else { "DISPOSABLE" }
        authMode         = $AuthMode
        createdAtUtc     = (Get-Date).ToUniversalTime().ToString("o")
        worktreePath     = $repoRoot
        repoCommit       = $repoCommit
        runtimeRoot      = $effectiveRuntimeRoot
        storageRoot      = $storageRoot
        bundlesRoot      = $effectiveBundlesRoot
        bundleId         = $BundleId
        bundleSha256     = $bundleInfo.BundleSha256
        calibratorSha256 = $bundleInfo.CalibratorSha256
        simulatorEnabled = [bool]$EnableSimulator
        migrationVersion = "V1-V$expectedMaxVersion"
        migrationCount   = $verifiedMigCount
        forceRlsTables   = $verifiedForceRls
        totalTables      = $verifiedTotalTables
        secretsFile      = $secretsFile
        uatCredFile      = if ($isPersistentMode) { $persistentCredFile } else { $null }
        gpuMode          = $gpuSummary
        container        = if ($containerId) {
            [pscustomobject]@{
                id         = $containerId
                name       = $containerName
                volumeName = $volumeName
                image      = "postgres:19.0-alpine3.23"
                hostPort   = $pgPort
                dbName     = $dbName
                labelKey   = "somnisense.runtime.mode"
                labelVal   = $Mode
                runIdLabel = $runId
            }
        } else { $null }
        processes        = @($trackedProcesses.ToArray())
        warnings         = @($warnings.ToArray())
    }
    Save-RuntimeState -RuntimeRoot $effectiveRuntimeRoot -State $st
}

try {
    $initHostPath = ((Join-Path $repoRoot "infra\postgres\init") -replace '\\', '/')

    # 10. Start or reuse PostgreSQL 19 container (strictly isolated from :5434 / :5435 / :8088)
    $existingCid = ""
    if ($isPersistentMode) {
        $rawCid = (& docker ps -a --filter "name=^/${containerName}$" --format "{{.ID}}" 2>$null | Out-String).Trim()
        if ($LASTEXITCODE -eq 0 -and -not [string]::IsNullOrWhiteSpace($rawCid)) {
            $existingCid = $rawCid
        }
    }

    if ($existingCid) {
        Write-Output "Reusing existing persistent $Mode PostgreSQL 19 container ($containerName)..."
        $fullId = (& docker inspect --format "{{.Id}}" $existingCid).Trim()
        $labelsRaw = (& docker inspect --format "{{json .Config.Labels}}" $fullId 2>$null | Out-String).Trim()
        $labelsObj = if ($labelsRaw) { $labelsRaw | ConvertFrom-Json } else { $null }
        $existingMode = if ($labelsObj -and ($labelsObj.PSObject.Properties.Name -contains "somnisense.runtime.mode")) { [string]$labelsObj."somnisense.runtime.mode" } else { "" }
        if ($existingMode -ne $Mode) {
            throw (New-RuntimeFailure -Category "OWNERSHIP_MISMATCH" -Message "Existing container $containerName does not carry label somnisense.runtime.mode=$Mode; refusing reuse.")
        }
        $containerId = $fullId
        $cState = (& docker inspect --format "{{.State.Status}}" $containerId).Trim()
        if ($cState -ne "running") {
            & docker start $containerId | Out-Null
            if ($LASTEXITCODE -ne 0) {
                throw (New-RuntimeFailure -Category "DATABASE_STARTUP_ERROR" -Message "Failed to start existing persistent $Mode container $containerName.")
            }
        }
    } else {
        $createdNewContainer = $true
        $portBind = if ($isPersistentMode) { "127.0.0.1:${persistentDbPort}:5432" } else { "127.0.0.1:0:5432" }
        if ($isPersistentMode) {
            Assert-PortsAvailable -Ports @($persistentDbPort)
        }
        $dockerArgs = @(
            "run", "-d",
            "--name", $containerName,
            "--memory", "256m",
            "--label", "somnisense.runtime.managed=true",
            "--label", "somnisense.runtime.mode=$Mode",
            "--label", "somnisense.runtime.run_id=$runId",
            "--label", "somnisense.runtime.worktree=$repoRoot",
            "-p", $portBind,
            "-e", "POSTGRES_DB=$dbName",
            "-e", "POSTGRES_USER=somnisense_pg_admin",
            "-e", "POSTGRES_PASSWORD=$pgAdminPwd",
            "-e", "SOMNISENSE_MIGRATOR_USER=somnisense_migrator",
            "-e", "SOMNISENSE_MIGRATOR_PASSWORD=$pgMigPwd",
            "-e", "SOMNISENSE_APP_USER=somnisense_app",
            "-e", "SOMNISENSE_APP_PASSWORD=$pgAppPwd",
            "-v", "${initHostPath}:/docker-entrypoint-initdb.d:ro"
        )
        if ($isPersistentMode) {
            $dockerArgs += @("-v", "${volumeName}:/var/lib/postgresql")
        }
        $dockerArgs += "postgres:19.0-alpine3.23"

        Write-Output "Starting PostgreSQL 19 container ($containerName, lifecycle=$(if($isPersistentMode){'PERSISTENT'}else{'DISPOSABLE'}))..."
        $cidOut = & docker @dockerArgs
        if ($LASTEXITCODE -ne 0 -or [string]::IsNullOrWhiteSpace($cidOut)) {
            throw (New-RuntimeFailure -Category "DATABASE_STARTUP_ERROR" -Message "Failed to launch PostgreSQL 19 container $containerName.")
        }
        $containerId = $cidOut.Trim()
    }

    $pgReady = $false
    for ($i = 0; $i -lt 40; $i++) {
        $st = (& docker inspect --format "{{.State.Status}}" $containerId 2>$null).Trim()
        if ($st -eq "exited" -or $st -eq "dead") {
            $errLog = (& docker logs --tail 25 $containerId 2>&1) -join "`n"
            throw (New-RuntimeFailure -Category "DATABASE_STARTUP_ERROR" -Message "PG19 container exited during initialization:`n$errLog")
        }
        $pMap = & docker port $containerId 5432/tcp 2>$null
        if ($pMap) {
            & docker exec $containerId pg_isready -U somnisense_pg_admin -d $dbName 2>$null | Out-Null
            if ($LASTEXITCODE -eq 0) { $pgReady = $true; break }
        }
        Start-Sleep -Seconds 1
    }
    if (-not $pgReady) {
        throw (New-RuntimeFailure -Category "DATABASE_STARTUP_ERROR" -Message "Timed out waiting for PostgreSQL readiness.")
    }
    $portLine = (& docker port $containerId 5432/tcp | Select-Object -First 1).Trim()
    $pgPort = [int](($portLine -split ':')[-1].Trim())
    if (Test-ProtectedPort -Port $pgPort) {
        throw (New-RuntimeFailure -Category "DATABASE_STARTUP_ERROR" -Message "Refusing protected database port $pgPort.")
    }
    Save-CurrentRuntimeState

    # 11. Apply Flyway V1-V<max> ONLY on newly created container (persistent modes reuse existing migrated schema)
    if ($createdNewContainer) {
        Write-Output "Applying Flyway V1-V$expectedMaxVersion ($expectedMigCount migrations) to 127.0.0.1:$pgPort/$dbName..."
        $cpDeps = (Get-Content -LiteralPath $cpFile -Raw -Encoding UTF8).Trim()
        $helperDir = Join-Path $stateDir "flyway-helper"
        New-Item -ItemType Directory -Force -Path $helperDir | Out-Null
        $helperJava = Join-Path $helperDir "MigrateDisposable.java"
        $helperClass = Join-Path $helperDir "MigrateDisposable.class"
        if (-not (Test-Path -LiteralPath $helperClass)) {
            $srcCode = @'
import org.flywaydb.core.Flyway;
public class MigrateDisposable {
  public static void main(String[] args) {
    String url = args[0];
    String user = args[1];
    String pwd = System.getenv("SOMNISENSE_MIGRATOR_PASSWORD");
    String loc = args[2];
    var res = Flyway.configure()
        .dataSource(url, user, pwd)
        .locations("filesystem:" + loc)
        .load()
        .migrate();
    System.out.println("FLYWAY_APPLIED=" + res.migrationsExecuted + " TARGET=" + res.targetSchemaVersion + " SUCCESS=" + res.success);
  }
}
'@
            [System.IO.File]::WriteAllText($helperJava, $srcCode, [System.Text.Encoding]::ASCII)
            & javac -cp "$targetClasses;$cpDeps" $helperJava
            if ($LASTEXITCODE -ne 0) {
                throw (New-RuntimeFailure -Category "DATABASE_STARTUP_ERROR" -Message "Failed to compile Flyway helper.")
            }
        }
        $env:SOMNISENSE_MIGRATOR_PASSWORD = $pgMigPwd
        try {
            $migOut = & java -cp "$helperDir;$targetClasses;$cpDeps" MigrateDisposable `
                "jdbc:postgresql://127.0.0.1:$pgPort/$dbName" `
                "somnisense_migrator" `
                $migrationDir 2>&1
            $migExit = $LASTEXITCODE
        } finally {
            Remove-Item Env:SOMNISENSE_MIGRATOR_PASSWORD -ErrorAction SilentlyContinue
        }
        [System.IO.File]::WriteAllText((Join-Path $logsDir "flyway.log"), ($migOut -join "`n"), (New-Object System.Text.UTF8Encoding($false)))
        if ($migExit -ne 0) {
            throw (New-RuntimeFailure -Category "DATABASE_STARTUP_ERROR" -Message "Flyway migration failed (see $logsDir\flyway.log).")
        }
    }

    # Verify exact V1-V<max>, FORCE RLS on every public table, and NOBYPASSRLS
    $rlsCheck = (& docker exec $containerId psql -U somnisense_pg_admin -d $dbName `
        -tAc "SELECT count(*) FROM flyway_schema_history WHERE success = true;" `
        -tAc "SELECT version FROM flyway_schema_history WHERE success = true ORDER BY installed_rank DESC LIMIT 1;" `
        -tAc "SELECT count(*) FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname='public' AND c.relkind='r' AND c.relname <> 'flyway_schema_history';" `
        -tAc "SELECT count(*) FILTER (WHERE c.relrowsecurity AND c.relforcerowsecurity) FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname='public' AND c.relkind='r' AND c.relname <> 'flyway_schema_history';" `
        -tAc "SELECT rolsuper || ':' || rolbypassrls FROM pg_roles WHERE rolname='somnisense_app';")
    $rlsExit = $LASTEXITCODE
    $rlsLines = @($rlsCheck | Where-Object { -not [string]::IsNullOrWhiteSpace($_) } | ForEach-Object { $_.Trim() })
    if ($rlsExit -ne 0 `
        -or $rlsLines.Count -lt 5 `
        -or [int]$rlsLines[0] -ne $expectedMigCount `
        -or $rlsLines[1] -ne $expectedMaxVersion `
        -or [int]$rlsLines[2] -lt 1 `
        -or [int]$rlsLines[3] -ne [int]$rlsLines[2] `
        -or $rlsLines[4] -ne "false:false") {
        throw (New-RuntimeFailure -Category "DATABASE_STARTUP_ERROR" -Message "PostgreSQL V1-V$expectedMaxVersion migration/RLS verification failed (exit=$rlsExit, $($rlsLines -join ', ')).")
    }
    $verifiedMigCount = [int]$rlsLines[0]
    $verifiedTotalTables = [int]$rlsLines[2]
    $verifiedForceRls = [int]$rlsLines[3]

    # Bind storage ownership marker after DB verification succeeds
    if (-not (Test-Path -LiteralPath (Join-Path $storageRoot ".somnisense-storage-owner.json"))) {
        [void](Write-StorageOwnershipMarker -StorageRoot $storageRoot -Mode $storageModeTag -DbName $dbName -ContainerName $containerName -VolumeName $volumeName)
    }
    Save-CurrentRuntimeState

    $storageRootFwd = ($storageRoot -replace '\\', '/')
    $bundlesRootFwd = ($effectiveBundlesRoot -replace '\\', '/')
    $cpDeps = (Get-Content -LiteralPath $cpFile -Raw -Encoding UTF8).Trim()

    # 12. Start Inference FastAPI (127.0.0.1:8090, strictly --workers 1)
    Write-Output "Starting inference_service (127.0.0.1:8090, --workers 1)..."
    Clear-SensitiveRuntimeEnv
    $env:SOMNISENSE_INTERNAL_SERVICE_TOKEN = $tokInf
    $env:SOMNISENSE_STORAGE_ROOT = $storageRootFwd
    $env:SOMNISENSE_RUNTIME_BUNDLES_ROOT = $bundlesRootFwd
    $env:SOMNISENSE_ACTIVE_BUNDLE_ID = $BundleId
    $env:PYTHONUNBUFFERED = "1"
    $infOut = Join-Path $logsDir "inference.stdout.log"
    $infErr = Join-Path $logsDir "inference.stderr.log"
    $infProc = Start-IsolatedProcessGroup -FilePath $infPython `
        -ArgumentList @("-m", "uvicorn", "somnisense_inference.main:app", "--host", "127.0.0.1", "--port", "8090", "--workers", "1") `
        -WorkingDirectory (Join-Path $repoRoot "inference_service") `
        -StdoutLog $infOut -StderrLog $infErr
    $startedHandles.Add([pscustomobject]@{ Role = "inference"; Proc = $infProc; Fragment = "somnisense_inference.main:app"; Out = $infOut; Err = $infErr; NewGroup = $true })
    Clear-SensitiveRuntimeEnv
    $infHealth = Wait-HttpEndpoint -Url "http://127.0.0.1:8090/internal/v1/health" -Headers @{ "X-Internal-Service-Token" = $tokInf } -TimeoutSeconds 90 -ServiceLabel "Inference FastAPI" -ProcessObject $infProc
    if ($infHealth.status -ne "UP" -or (-not $infHealth.runtime_bundle.manifest_verified)) {
        throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "Inference reported bundle unverified or non-UP status.")
    }
    $infReady = Wait-HttpEndpoint -Url "http://127.0.0.1:8090/internal/v1/readiness" -Headers @{ "X-Internal-Service-Token" = $tokInf } -TimeoutSeconds 30 -ServiceLabel "Inference FastAPI Readiness" -ProcessObject $infProc
    if ($infReady.status -ne "UP") {
        throw (New-RuntimeFailure -Category "SERVICE_HEALTH_ERROR" -Message "Inference readiness status is $($infReady.status).")
    }
    Add-TrackedProcess -List $trackedProcesses -Role "inference" -ProcessObj $infProc -CommandLineFragment "somnisense_inference.main:app" -StdoutLog $infOut -StderrLog $infErr -CreatedNewProcessGroup $true
    Save-CurrentRuntimeState

    # 13. Optional Simulator FastAPI (127.0.0.1:8091) — DISABLED by default
    if ($EnableSimulator) {
        Write-Output "Starting optional simulator_service (127.0.0.1:8091)..."
        Clear-SensitiveRuntimeEnv
        $env:SOMNISENSE_SIMULATOR_SERVICE_TOKEN = $tokSim
        $env:SOMNISENSE_STORAGE_ROOT = $storageRootFwd
        $env:PYTHONUNBUFFERED = "1"
        $simOut = Join-Path $logsDir "simulator.stdout.log"
        $simErr = Join-Path $logsDir "simulator.stderr.log"
        $simProc = Start-IsolatedProcessGroup -FilePath $simPython `
            -ArgumentList @("-m", "somnisense_sim_service.main") `
            -WorkingDirectory (Join-Path $repoRoot "simulator_service") `
            -StdoutLog $simOut -StderrLog $simErr
        $startedHandles.Add([pscustomobject]@{ Role = "simulator"; Proc = $simProc; Fragment = "somnisense_sim_service.main"; Out = $simOut; Err = $simErr; NewGroup = $true })
        Clear-SensitiveRuntimeEnv
        $simHealth = Wait-HttpEndpoint -Url "http://127.0.0.1:8091/internal/v1/health" -Headers @{ "X-Internal-Service-Token" = $tokSim } -TimeoutSeconds 45 -ServiceLabel "Simulator FastAPI" -ProcessObject $simProc
        if ($simHealth.status -ne "UP") {
            throw (New-RuntimeFailure -Category "SERVICE_HEALTH_ERROR" -Message "Simulator health status is $($simHealth.status).")
        }
        Add-TrackedProcess -List $trackedProcesses -Role "simulator" -ProcessObj $simProc -CommandLineFragment "somnisense_sim_service.main" -StdoutLog $simOut -StderrLog $simErr -CreatedNewProcessGroup $true
        Save-CurrentRuntimeState
    }

    # 14. Start Spring Boot Gateway (127.0.0.1:8081, -Xmx512m, SPRING_FLYWAY_ENABLED=false, somnisense_app only)
    Write-Output "Starting Spring Boot backend (127.0.0.1:8081, mode=$Mode, auth=$AuthMode, simulator=$($EnableSimulator.IsPresent))..."
    Clear-SensitiveRuntimeEnv
    $env:SOMNISENSE_DB_HOST = "127.0.0.1"
    $env:SOMNISENSE_DB_PORT = "$pgPort"
    $env:SOMNISENSE_DB_NAME = $dbName
    $env:SOMNISENSE_APP_USER = "somnisense_app"
    $env:SOMNISENSE_APP_PASSWORD = $pgAppPwd
    $env:SPRING_FLYWAY_ENABLED = "false"
    $env:SERVER_PORT = "8081"
    $env:SOMNISENSE_STORAGE_ROOT = $storageRootFwd
    $env:SOMNISENSE_RUNTIME_BUNDLES_ROOT = $bundlesRootFwd
    $env:SOMNISENSE_LOCAL_JWT_SECRET = $jwtSec
    $env:SOMNISENSE_INFERENCE_ENABLED = "true"
    $env:SOMNISENSE_INTERNAL_SERVICE_TOKEN = $tokInf
    if ($AuthMode -eq "oidc") {
        $env:SOMNISENSE_OIDC_ENABLED = "true"
        $env:OIDC_ISSUER_URI = $callerOidcIssuer
        $env:SOMNISENSE_OIDC_CLIENT_ID = $callerOidcClientId
        $env:SOMNISENSE_OIDC_CLIENT_SECRET = $callerOidcClientSecret
        $env:SOMNISENSE_OIDC_EXPECTED_AUDIENCE = $callerOidcAudience
    } else {
        $env:SOMNISENSE_OIDC_ENABLED = "false"
    }
    if ($EnableSimulator) {
        $env:SOMNISENSE_SIMULATOR_ENABLED = "true"
        $env:SOMNISENSE_SIMULATOR_SERVICE_TOKEN = $tokSim
    } else {
        $env:SOMNISENSE_SIMULATOR_ENABLED = "false"
    }
    $beOut = Join-Path $logsDir "backend.stdout.log"
    $beErr = Join-Path $logsDir "backend.stderr.log"
    $beProc = Start-IsolatedProcessGroup -FilePath "java" `
        -ArgumentList @("-Xmx512m", "-cp", "target\classes;$cpDeps", "com.somnisense.advanced.SomnisenseAdvancedApplication", "--spring.profiles.active=local") `
        -WorkingDirectory (Join-Path $repoRoot "backend") `
        -StdoutLog $beOut -StderrLog $beErr
    $startedHandles.Add([pscustomobject]@{ Role = "backend"; Proc = $beProc; Fragment = "SomnisenseAdvancedApplication"; Out = $beOut; Err = $beErr; NewGroup = $true })
    Clear-SensitiveRuntimeEnv
    $beHealth = Wait-HttpEndpoint -Url "http://127.0.0.1:8081/actuator/health" -TimeoutSeconds 90 -ServiceLabel "Spring Boot Backend" -ProcessObject $beProc
    $beReady = Wait-HttpEndpoint -Url "http://127.0.0.1:8081/actuator/health/readiness" -TimeoutSeconds 30 -ServiceLabel "Spring Boot Readiness" -ProcessObject $beProc
    if ($beHealth.status -ne "UP" -or $beReady.status -ne "UP") {
        throw (New-RuntimeFailure -Category "SERVICE_HEALTH_ERROR" -Message "Backend health/readiness non-UP.")
    }
    Add-TrackedProcess -List $trackedProcesses -Role "backend" -ProcessObj $beProc -CommandLineFragment "SomnisenseAdvancedApplication" -StdoutLog $beOut -StderrLog $beErr -CreatedNewProcessGroup $true
    Save-CurrentRuntimeState

    # 15. Start React + Vite (127.0.0.1:5173) strictly with ZERO backend secrets in env
    Write-Output "Starting React + Vite frontend (127.0.0.1:5173, auth=$AuthMode)..."
    Clear-SensitiveRuntimeEnv
    if ($AuthMode -eq "oidc") {
        $env:VITE_AUTH_MODE = "bff-oidc"
    }
    $feOut = Join-Path $logsDir "frontend.stdout.log"
    $feErr = Join-Path $logsDir "frontend.stderr.log"
    $feProc = Start-IsolatedProcessGroup -FilePath "node" `
        -ArgumentList @("node_modules\vite\bin\vite.js", "--host", "127.0.0.1", "--port", "5173") `
        -WorkingDirectory (Join-Path $repoRoot "frontend") `
        -StdoutLog $feOut -StderrLog $feErr
    $startedHandles.Add([pscustomobject]@{ Role = "frontend"; Proc = $feProc; Fragment = "vite.js"; Out = $feOut; Err = $feErr; NewGroup = $true })
    Clear-SensitiveRuntimeEnv
    $feProxy = Wait-HttpEndpoint -Url "http://127.0.0.1:5173/actuator/health" -TimeoutSeconds 45 -ServiceLabel "React Vite Frontend Proxy" -ProcessObject $feProc
    if ($feProxy.status -ne "UP") {
        throw (New-RuntimeFailure -Category "SERVICE_HEALTH_ERROR" -Message "Frontend proxy health status is $($feProxy.status).")
    }
    Add-TrackedProcess -List $trackedProcesses -Role "frontend" -ProcessObj $feProc -CommandLineFragment "vite.js" -StdoutLog $feOut -StderrLog $feErr -CreatedNewProcessGroup $true
    Save-CurrentRuntimeState

    Write-Output ""
    Write-Output "=== SOMNISENSE ADVANCED Local Runtime Started ($($Mode.ToUpper())) ==="
    Write-Output ("Run ID        : {0}" -f $runId)
    Write-Output ("DB Lifecycle  : {0} ({1} at 127.0.0.1:{2}/{3}, {4}/{5} V1-V{6}, {7}/{8} FORCE RLS, NOBYPASSRLS)" -f $(if($isPersistentMode){'PERSISTENT'}else{'DISPOSABLE'}), $containerName, $pgPort, $dbName, $verifiedMigCount, $expectedMigCount, $expectedMaxVersion, $verifiedForceRls, $verifiedTotalTables)
    Write-Output ("Auth Mode     : {0}" -f $(if($AuthMode -eq 'oidc'){"Keycloak OIDC BFF ($callerOidcIssuer)"}else{"LOCAL DEV ROLE-MINTING ONLY (loopback synthetic testing; NOT Keycloak OIDC)"}))
    Write-Output ("Application   : http://127.0.0.1:5173/")
    Write-Output ("Backend       : http://127.0.0.1:8081/actuator/health (UP, readiness=UP)")
    Write-Output ("Inference     : http://127.0.0.1:8090/internal/v1/health (UP, readiness=UP, {0})" -f $gpuSummary)
    if ($EnableSimulator) {
        Write-Output "Simulator     : http://127.0.0.1:8091/internal/v1/health (UP, opt-in -EnableSimulator)"
    } else {
        Write-Output "Simulator     : DISABLED (optional; pass -EnableSimulator to launch 127.0.0.1:8091)"
    }
    Write-Output ("Bundle        : {0} v{1} ({2} artifacts, SHA-256 + calibrator verified)" -f $bundleInfo.BundleId, $bundleInfo.BundleVersion, $bundleInfo.ArtifactCount)
    Write-Output ("Storage Root  : {0}" -f $storageRoot)
    Write-Output ("Logs          : {0}" -f $logsDir)
    Write-Output "Next commands : .\scripts\runtime\status-local.ps1 -Mode $Mode  |  .\scripts\runtime\stop-local.ps1 -Mode $Mode"
    exit 0
} catch {
    Clear-SensitiveRuntimeEnv
    Write-Warning ("Startup failed: {0}" -f $_.Exception.Message)
    foreach ($sh in $startedHandles) {
        $knownPids = @($trackedProcesses | ForEach-Object { $_.pid })
        if ($sh.Proc.Id -notin $knownPids) {
            Add-TrackedProcess -List $trackedProcesses -Role $sh.Role -ProcessObj $sh.Proc -CommandLineFragment $sh.Fragment -StdoutLog $sh.Out -StderrLog $sh.Err -CreatedNewProcessGroup ([bool]$sh.NewGroup)
        }
    }
    if ($containerId -or $trackedProcesses.Count -gt 0) {
        Save-CurrentRuntimeState
        Write-Warning "Invoking safe shutdown (database & storage preserved on any stop failure)..."
        try {
            & (Join-Path $PSScriptRoot "stop-local.ps1") -Mode $Mode -RuntimeRoot $effectiveRuntimeRoot
        } catch {
            Write-Warning ("Safe shutdown preserved state for manual recovery: {0}" -f $_.Exception.Message)
        }
    } elseif (Test-Path -LiteralPath $secretsFile) {
        Remove-Item -LiteralPath $secretsFile -Force -ErrorAction SilentlyContinue
    }
    throw
} finally {
    Restore-CallerOidcEnv
}
