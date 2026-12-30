Set-StrictMode -Version Latest

# Authoritative V6 commitments for P6B_Hardened6B_DualPath_PlattCal_v1
$script:P6bExpectedBundleId = "P6B_Hardened6B_DualPath_PlattCal_v1"
$script:P6bExpectedBundleSha256 = "8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358"
$script:P6bExpectedCalibratorSha256 = "30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34"
$script:P6bExpectedVersion = "1.0.0"

# Embedded Win32 helper for CREATE_NEW_CONSOLE + SW_HIDE launch and isolated CTRL_C_EVENT delivery
if (-not ("SomniSense.Win32Proc" -as [type])) {
    Add-Type -TypeDefinition @"
using System;
using System.ComponentModel;
using System.Runtime.InteropServices;
using System.Text;

namespace SomniSense {
    public static class Win32Proc {
        private const uint GENERIC_READ = 0x80000000;
        private const uint GENERIC_WRITE = 0x40000000;
        private const uint FILE_SHARE_READ = 0x00000001;
        private const uint FILE_SHARE_WRITE = 0x00000002;
        private const uint OPEN_EXISTING = 3;
        private const uint CREATE_ALWAYS = 2;
        private const uint FILE_ATTRIBUTE_NORMAL = 0x00000080;
        private const uint STARTF_USESHOWWINDOW = 0x00000001;
        private const uint STARTF_USESTDHANDLES = 0x00000100;
        private const short SW_HIDE = 0;
        private const uint CREATE_NEW_CONSOLE = 0x00000010;
        private const uint CREATE_UNICODE_ENVIRONMENT = 0x00000400;
        public const uint CTRL_C_EVENT = 0;

        [StructLayout(LayoutKind.Sequential)]
        private struct SECURITY_ATTRIBUTES {
            public int nLength;
            public IntPtr lpSecurityDescriptor;
            public bool bInheritHandle;
        }

        [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
        private struct STARTUPINFO {
            public int cb;
            public string lpReserved;
            public string lpDesktop;
            public string lpTitle;
            public int dwX;
            public int dwY;
            public int dwXSize;
            public int dwYSize;
            public int dwXCountChars;
            public int dwYCountChars;
            public int dwFillAttribute;
            public uint dwFlags;
            public short wShowWindow;
            public short cbReserved2;
            public IntPtr lpReserved2;
            public IntPtr hStdInput;
            public IntPtr hStdOutput;
            public IntPtr hStdError;
        }

        [StructLayout(LayoutKind.Sequential)]
        private struct PROCESS_INFORMATION {
            public IntPtr hProcess;
            public IntPtr hThread;
            public uint dwProcessId;
            public uint dwThreadId;
        }

        [DllImport("kernel32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
        private static extern IntPtr CreateFileW(
            string lpFileName, uint dwDesiredAccess, uint dwShareMode,
            ref SECURITY_ATTRIBUTES lpSecurityAttributes, uint dwCreationDisposition,
            uint dwFlagsAndAttributes, IntPtr hTemplateFile);

        [DllImport("kernel32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
        private static extern bool CreateProcessW(
            string lpApplicationName, StringBuilder lpCommandLine,
            IntPtr lpProcessAttributes, IntPtr lpThreadAttributes,
            bool bInheritHandles, uint dwCreationFlags,
            IntPtr lpEnvironment, string lpCurrentDirectory,
            ref STARTUPINFO lpStartupInfo, out PROCESS_INFORMATION lpProcessInformation);

        [DllImport("kernel32.dll", SetLastError = true)]
        private static extern bool CloseHandle(IntPtr hObject);

        private static readonly IntPtr INVALID_HANDLE_VALUE = new IntPtr(-1);

        private static string QuoteArg(string arg) {
            if (string.IsNullOrEmpty(arg)) return "\"\"";
            bool needsQuotes = false;
            foreach (char c in arg) {
                if (c == ' ' || c == '\t' || c == '"') { needsQuotes = true; break; }
            }
            if (!needsQuotes) return arg;
            StringBuilder sb = new StringBuilder();
            sb.Append('"');
            int backslashes = 0;
            foreach (char c in arg) {
                if (c == '\\') {
                    backslashes++;
                } else if (c == '"') {
                    sb.Append('\\', backslashes * 2 + 1);
                    sb.Append('"');
                    backslashes = 0;
                } else {
                    if (backslashes > 0) { sb.Append('\\', backslashes); backslashes = 0; }
                    sb.Append(c);
                }
            }
            if (backslashes > 0) sb.Append('\\', backslashes * 2);
            sb.Append('"');
            return sb.ToString();
        }

        public static uint StartIsolated(string filePath, string[] args, string workingDir, string stdoutLog, string stderrLog) {
            SECURITY_ATTRIBUTES sa = new SECURITY_ATTRIBUTES();
            sa.nLength = Marshal.SizeOf(typeof(SECURITY_ATTRIBUTES));
            sa.lpSecurityDescriptor = IntPtr.Zero;
            sa.bInheritHandle = true;

            IntPtr hIn = INVALID_HANDLE_VALUE;
            IntPtr hOut = INVALID_HANDLE_VALUE;
            IntPtr hErr = INVALID_HANDLE_VALUE;
            try {
                hIn = CreateFileW("NUL", GENERIC_READ, FILE_SHARE_READ | FILE_SHARE_WRITE, ref sa, OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, IntPtr.Zero);
                hOut = CreateFileW(stdoutLog, GENERIC_WRITE, FILE_SHARE_READ | FILE_SHARE_WRITE, ref sa, CREATE_ALWAYS, FILE_ATTRIBUTE_NORMAL, IntPtr.Zero);
                hErr = CreateFileW(stderrLog, GENERIC_WRITE, FILE_SHARE_READ | FILE_SHARE_WRITE, ref sa, CREATE_ALWAYS, FILE_ATTRIBUTE_NORMAL, IntPtr.Zero);
                if (hIn == INVALID_HANDLE_VALUE || hOut == INVALID_HANDLE_VALUE || hErr == INVALID_HANDLE_VALUE) {
                    throw new Win32Exception(Marshal.GetLastWin32Error(), "Failed opening redirected handles for child process.");
                }

                StringBuilder cmd = new StringBuilder();
                cmd.Append(QuoteArg(filePath));
                if (args != null) {
                    foreach (string a in args) {
                        cmd.Append(' ');
                        cmd.Append(QuoteArg(a));
                    }
                }

                STARTUPINFO si = new STARTUPINFO();
                si.cb = Marshal.SizeOf(typeof(STARTUPINFO));
                si.dwFlags = STARTF_USESTDHANDLES | STARTF_USESHOWWINDOW;
                si.wShowWindow = SW_HIDE;
                si.hStdInput = hIn;
                si.hStdOutput = hOut;
                si.hStdError = hErr;

                PROCESS_INFORMATION pi;
                // CREATE_NEW_CONSOLE + SW_HIDE gives each service its own isolated hidden console so
                // CTRL_C_EVENT triggers JVM/uvicorn/node graceful shutdown hooks without ever signaling the caller.
                uint flags = CREATE_NEW_CONSOLE | CREATE_UNICODE_ENVIRONMENT;
                bool ok = CreateProcessW(filePath, cmd, IntPtr.Zero, IntPtr.Zero, true, flags, IntPtr.Zero, workingDir, ref si, out pi);
                if (!ok) {
                    throw new Win32Exception(Marshal.GetLastWin32Error(), "CreateProcessW failed for " + filePath);
                }
                CloseHandle(pi.hThread);
                CloseHandle(pi.hProcess);
                return pi.dwProcessId;
            } finally {
                if (hIn != INVALID_HANDLE_VALUE) CloseHandle(hIn);
                if (hOut != INVALID_HANDLE_VALUE) CloseHandle(hOut);
                if (hErr != INVALID_HANDLE_VALUE) CloseHandle(hErr);
            }
        }
    }
}
"@ | Out-Null
}

function Start-IsolatedProcessGroup {
    param(
        [Parameter(Mandatory = $true)][string]$FilePath,
        [Parameter(Mandatory = $true)][string[]]$ArgumentList,
        [Parameter(Mandatory = $true)][string]$WorkingDirectory,
        [Parameter(Mandatory = $true)][string]$StdoutLog,
        [Parameter(Mandatory = $true)][string]$StderrLog
    )
    $resolvedExe = if ([System.IO.Path]::IsPathRooted($FilePath)) {
        $FilePath
    } else {
        $cmdInfo = Get-Command $FilePath -CommandType Application -ErrorAction Stop | Select-Object -First 1
        $cmdInfo.Source
    }
    $outParent = Split-Path -Parent $StdoutLog
    $errParent = Split-Path -Parent $StderrLog
    if ($outParent -and -not (Test-Path -LiteralPath $outParent)) { New-Item -ItemType Directory -Force -Path $outParent | Out-Null }
    if ($errParent -and -not (Test-Path -LiteralPath $errParent)) { New-Item -ItemType Directory -Force -Path $errParent | Out-Null }
    $childPid = [SomniSense.Win32Proc]::StartIsolated($resolvedExe, $ArgumentList, $WorkingDirectory, $StdoutLog, $StderrLog)
    try {
        return [System.Diagnostics.Process]::GetProcessById([int]$childPid)
    } catch {
        throw (New-RuntimeFailure -Category "SERVICE_HEALTH_ERROR" -Message "Child process $resolvedExe (PID $childPid) exited immediately after launch. Inspect stderr log: $StderrLog")
    }
}

function Send-IsolatedCtrlBreak {
    param(
        [Parameter(Mandatory = $true)][uint32]$ProcessGroupId,
        [ValidateSet(0, 1)][uint32]$CtrlEvent = 0
    )
    # Run AttachConsole + GenerateConsoleCtrlEvent inside a disposable helper process so the caller's console is NEVER detached or signaled.
    # CtrlEvent=0 (CTRL_C_EVENT) with dwProcessGroupId=0 targets ONLY the child's isolated hidden console (CREATE_NEW_CONSOLE),
    # triggering HotSpot JVM shutdown hooks (unlike CTRL_BREAK_EVENT which only dumps threads on Windows).
    $targetGroup = if ($CtrlEvent -eq 0) { 0 } else { $ProcessGroupId }
    $helperCode = @"
Add-Type -TypeDefinition '
using System;
using System.Runtime.InteropServices;
public static class CtlHelper {
    [DllImport("kernel32.dll", SetLastError = true)] public static extern bool FreeConsole();
    [DllImport("kernel32.dll", SetLastError = true)] public static extern bool AttachConsole(uint dwProcessId);
    [DllImport("kernel32.dll", SetLastError = true)] public static extern bool GenerateConsoleCtrlEvent(uint dwCtrlEvent, uint dwProcessGroupId);
    [DllImport("kernel32.dll", SetLastError = true)] public static extern bool SetConsoleCtrlHandler(IntPtr HandlerRoutine, bool Add);
}';
[void][CtlHelper]::FreeConsole();
if ([CtlHelper]::AttachConsole($ProcessGroupId)) {
    [void][CtlHelper]::SetConsoleCtrlHandler([IntPtr]::Zero, `$true);
    [void][CtlHelper]::GenerateConsoleCtrlEvent($CtrlEvent, $targetGroup);
    Start-Sleep -Milliseconds 150;
    [void][CtlHelper]::FreeConsole();
}
"@
    $encoded = [Convert]::ToBase64String([System.Text.Encoding]::Unicode.GetBytes($helperCode))
    $p = Start-Process -FilePath "powershell.exe" -ArgumentList "-NoProfile", "-NonInteractive", "-EncodedCommand", $encoded -WindowStyle Hidden -PassThru
    if (-not $p.WaitForExit(8000)) {
        try { $p.Kill() } catch {}
    }
}

function New-RuntimeFailure {
    param(
        [Parameter(Mandatory = $true)][string]$Category,
        [Parameter(Mandatory = $true)][string]$Message
    )
    $ex = New-Object System.Exception("[$Category] $Message")
    $ex.Data["RuntimeCategory"] = $Category
    return $ex
}

function Resolve-RepoRoot {
    param([string]$CandidateRoot)
    if ($CandidateRoot) {
        return (Resolve-Path -LiteralPath $CandidateRoot).Path
    }
    return (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot "..\..")).Path
}

function Test-ReparsePointInPath {
    param([Parameter(Mandatory = $true)][string]$FullPath)
    $cursor = $FullPath
    while (-not [string]::IsNullOrWhiteSpace($cursor)) {
        if (Test-Path -LiteralPath $cursor) {
            $item = Get-Item -LiteralPath $cursor -Force -ErrorAction Stop
            if (($item.Attributes -band [System.IO.FileAttributes]::ReparsePoint) -ne 0) {
                return $cursor
            }
        }
        $parent = [System.IO.Path]::GetDirectoryName($cursor)
        if ([string]::IsNullOrWhiteSpace($parent) -or $parent -eq $cursor) {
            break
        }
        $cursor = $parent
    }
    return $null
}

function Resolve-ApprovedLocalPath {
    param(
        [Parameter(Mandatory = $true)][string]$CandidatePath,
        [Parameter(Mandatory = $true)][string]$RepoRoot,
        [Parameter(Mandatory = $true)][string]$Label
    )
    if ([string]::IsNullOrWhiteSpace($CandidatePath)) {
        throw (New-RuntimeFailure -Category "INVALID_PATH" -Message "$Label must not be blank.")
    }
    $trimmed = $CandidatePath.Trim()
    if ($trimmed -match '^(\\\\|//)') {
        throw (New-RuntimeFailure -Category "INVALID_PATH" -Message "$Label must not be a UNC or network path: $trimmed")
    }
    if ($trimmed -match '^[Ff]:[\\/]') {
        throw (New-RuntimeFailure -Category "INVALID_PATH" -Message "$Label must never target the F: drive.")
    }
    if ($trimmed -match '(^|[\\/])\.\.([\\/]|$)') {
        throw (New-RuntimeFailure -Category "INVALID_PATH" -Message "$Label must not contain path traversal segments ('..').")
    }
    if ($trimmed -notmatch '^[Cc]:[\\/]') {
        throw (New-RuntimeFailure -Category "INVALID_PATH" -Message "$Label in normal acceptance mode must reside on the approved C: drive (got: $trimmed).")
    }
    if ($trimmed.Substring(2).Contains(":")) {
        throw (New-RuntimeFailure -Category "INVALID_PATH" -Message "$Label must not contain alternate data stream ':' characters: $trimmed")
    }

    $normalized = [System.IO.Path]::GetFullPath($trimmed).TrimEnd('\')
    $repoNorm = [System.IO.Path]::GetFullPath($RepoRoot).TrimEnd('\')
    $approvedRoots = @(
        (Join-Path $repoNorm "data")
    )
    $isInsideApproved = $false
    foreach ($root in $approvedRoots) {
        $rootNorm = [System.IO.Path]::GetFullPath($root).TrimEnd('\')
        if ($normalized.Equals($rootNorm, [System.StringComparison]::OrdinalIgnoreCase) -or
            $normalized.StartsWith($rootNorm + '\', [System.StringComparison]::OrdinalIgnoreCase)) {
            $isInsideApproved = $true
            break
        }
    }
    if (-not $isInsideApproved) {
        throw (New-RuntimeFailure -Category "INVALID_PATH" -Message "$Label ($normalized) resolves outside approved C: acceptance roots ($(($approvedRoots -join ', '))).")
    }

    $reparse = Test-ReparsePointInPath -FullPath $normalized
    if ($reparse) {
        throw (New-RuntimeFailure -Category "INVALID_PATH" -Message "$Label contains unsafe reparse point / symlink / junction at: $reparse")
    }
    return $normalized
}

function Get-DefaultRuntimeRoot {
    param(
        [string]$Override,
        [string]$RepoRoot = "",
        [ValidateSet("uat", "smoke", "local")][string]$Mode = "uat"
    )
    $root = if ($RepoRoot -and -not [string]::IsNullOrWhiteSpace($RepoRoot)) { $RepoRoot } else { Resolve-RepoRoot }
    if ($Override -and -not [string]::IsNullOrWhiteSpace($Override)) {
        return (Resolve-ApprovedLocalPath -CandidatePath $Override -RepoRoot $root -Label "RuntimeRoot")
    }
    $sub = switch ($Mode) {
        "smoke" { "data\smoke_runtime" }
        "local" { "data\local_runtime" }
        default { "data\uat_runtime" }
    }
    return (Resolve-ApprovedLocalPath -CandidatePath (Join-Path $root $sub) -RepoRoot $root -Label "RuntimeRoot")
}

function Get-DefaultBundlesRoot {
    param(
        [string]$Override,
        [string]$RepoRoot = ""
    )
    $root = if ($RepoRoot -and -not [string]::IsNullOrWhiteSpace($RepoRoot)) { $RepoRoot } else { Resolve-RepoRoot }
    if ($Override -and -not [string]::IsNullOrWhiteSpace($Override)) {
        return (Resolve-ApprovedLocalPath -CandidatePath $Override -RepoRoot $root -Label "BundlesRoot")
    }
    return (Resolve-ApprovedLocalPath -CandidatePath (Join-Path $root "data\runtime_bundles") -RepoRoot $root -Label "BundlesRoot")
}

function Write-ProtectedSecretFile {
    param(
        [Parameter(Mandatory = $true)][string]$Path,
        [Parameter(Mandatory = $true)][string]$Content
    )
    $parent = Split-Path -Parent $Path
    if ($parent -and -not (Test-Path -LiteralPath $parent)) {
        New-Item -ItemType Directory -Force -Path $parent | Out-Null
    }
    # SEC-01: Create empty file first, lock DACL to current user + SYSTEM BEFORE writing secret bytes (eliminates write-before-ACL TOCTOU).
    $utf8NoBom = New-Object System.Text.UTF8Encoding($false)
    if (Test-Path -LiteralPath $Path) {
        [System.IO.File]::WriteAllText($Path, "", $utf8NoBom)
    } else {
        $fs = [System.IO.File]::Open($Path, [System.IO.FileMode]::CreateNew, [System.IO.FileAccess]::Write, [System.IO.FileShare]::None)
        $fs.Dispose()
    }

    $currentUserSid = [System.Security.Principal.WindowsIdentity]::GetCurrent().User
    $systemSid = New-Object System.Security.Principal.SecurityIdentifier("S-1-5-18")
    $allowedSids = @($currentUserSid.Value, $systemSid.Value)

    $acl = Get-Acl -LiteralPath $Path
    $acl.SetAccessRuleProtection($true, $false)
    foreach ($rule in @($acl.GetAccessRules($true, $true, [System.Security.Principal.SecurityIdentifier]))) {
        if ($rule.IdentityReference.Value -notin $allowedSids) {
            [void]$acl.RemoveAccessRuleSpecific($rule)
        }
    }
    $full = [System.Security.AccessControl.FileSystemRights]::FullControl
    $allow = [System.Security.AccessControl.AccessControlType]::Allow
    $acl.AddAccessRule((New-Object System.Security.AccessControl.FileSystemAccessRule($currentUserSid, $full, $allow)))
    $acl.AddAccessRule((New-Object System.Security.AccessControl.FileSystemAccessRule($systemSid, $full, $allow)))
    Set-Acl -LiteralPath $Path -AclObject $acl

    if (-not (Test-ProtectedSecretFileAcl -Path $Path)) {
        Remove-Item -LiteralPath $Path -Force -ErrorAction SilentlyContinue
        throw (New-RuntimeFailure -Category "SECRET_ACL_ERROR" -Message "Failed to enforce restrictive ACL on secret file: $Path")
    }
    [System.IO.File]::WriteAllText($Path, $Content, $utf8NoBom)
}

function Test-ProtectedSecretFileAcl {
    param([Parameter(Mandatory = $true)][string]$Path)
    if (-not (Test-Path -LiteralPath $Path)) {
        return $false
    }
    $acl = Get-Acl -LiteralPath $Path
    if (-not $acl.AreAccessRulesProtected) {
        return $false
    }
    $currentSidVal = [System.Security.Principal.WindowsIdentity]::GetCurrent().User.Value
    $allowedSids = @($currentSidVal, "S-1-5-18")
    $rules = @($acl.GetAccessRules($true, $true, [System.Security.Principal.SecurityIdentifier]))
    if ($rules.Count -eq 0) {
        return $false
    }
    $hasCurrentUser = $false
    $hasSystem = $false
    foreach ($rule in $rules) {
        if ($rule.AccessControlType -eq [System.Security.AccessControl.AccessControlType]::Allow) {
            $sidVal = $rule.IdentityReference.Value
            if ($sidVal -notin $allowedSids) {
                return $false
            }
            if ($sidVal -eq $currentSidVal) { $hasCurrentUser = $true }
            if ($sidVal -eq "S-1-5-18") { $hasSystem = $true }
        }
    }
    return ($hasCurrentUser -and $hasSystem)
}

function Write-StorageOwnershipMarker {
    param(
        [Parameter(Mandatory = $true)][string]$StorageRoot,
        [Parameter(Mandatory = $true)][ValidateSet("persistent-uat", "persistent-local", "disposable-smoke")][string]$Mode,
        [Parameter(Mandatory = $true)][string]$DbName,
        [Parameter(Mandatory = $true)][string]$ContainerName,
        [string]$VolumeName = ""
    )
    New-Item -ItemType Directory -Force -Path $StorageRoot | Out-Null
    $markerPath = Join-Path $StorageRoot ".somnisense-storage-owner.json"
    $payload = [pscustomobject]@{
        schemaVersion = 1
        mode          = $Mode
        dbName        = $DbName
        containerName = $ContainerName
        volumeName    = $VolumeName
        createdAtUtc  = (Get-Date).ToUniversalTime().ToString("o")
    } | ConvertTo-Json -Depth 4
    [System.IO.File]::WriteAllText($markerPath, $payload, (New-Object System.Text.UTF8Encoding($false)))
    return $markerPath
}

function Test-StorageOwnershipMarker {
    param(
        [Parameter(Mandatory = $true)][string]$StorageRoot,
        [Parameter(Mandatory = $true)][ValidateSet("persistent-uat", "persistent-local", "disposable-smoke")][string]$ExpectedMode,
        [Parameter(Mandatory = $true)][string]$ExpectedDbName,
        [string]$ExpectedVolumeName = ""
    )
    $markerPath = Join-Path $StorageRoot ".somnisense-storage-owner.json"
    if (-not (Test-Path -LiteralPath $markerPath)) {
        $existingItems = @(Get-ChildItem -LiteralPath $StorageRoot -Force -ErrorAction SilentlyContinue)
        if ($existingItems.Count -gt 0) {
            throw (New-RuntimeFailure -Category "STORAGE_OWNERSHIP_MISMATCH" -Message "Storage root $StorageRoot already contains unowned files without .somnisense-storage-owner.json. Refusing to attach.")
        }
        return $null
    }
    try {
        $marker = Get-Content -LiteralPath $markerPath -Raw -Encoding UTF8 | ConvertFrom-Json
    } catch {
        throw (New-RuntimeFailure -Category "STORAGE_OWNERSHIP_MISMATCH" -Message "Corrupted storage ownership marker at ${markerPath}: $($_.Exception.Message)")
    }
    if ($marker.mode -ne $ExpectedMode -or $marker.dbName -ne $ExpectedDbName) {
        throw (New-RuntimeFailure -Category "STORAGE_OWNERSHIP_MISMATCH" -Message "Storage root $StorageRoot belongs to mode=$($marker.mode), db=$($marker.dbName); refusing attach for mode=$ExpectedMode, db=$ExpectedDbName.")
    }
    if ($ExpectedVolumeName -and $marker.volumeName -and $marker.volumeName -ne $ExpectedVolumeName) {
        throw (New-RuntimeFailure -Category "STORAGE_OWNERSHIP_MISMATCH" -Message "Storage root $StorageRoot is bound to volume $($marker.volumeName), not $ExpectedVolumeName.")
    }
    return $marker
}

function Get-RuntimeStatePath {
    param([Parameter(Mandatory = $true)][string]$RuntimeRoot)
    return (Join-Path $RuntimeRoot "state\runtime-state.json")
}

function Read-RuntimeState {
    param([Parameter(Mandatory = $true)][string]$RuntimeRoot)
    $path = Get-RuntimeStatePath -RuntimeRoot $RuntimeRoot
    if (-not (Test-Path -LiteralPath $path)) {
        return $null
    }
    $raw = Get-Content -LiteralPath $path -Raw -Encoding UTF8
    if ([string]::IsNullOrWhiteSpace($raw)) {
        return $null
    }
    return ($raw | ConvertFrom-Json)
}

function Save-RuntimeState {
    param(
        [Parameter(Mandatory = $true)][string]$RuntimeRoot,
        [Parameter(Mandatory = $true)]$State
    )
    $stateDir = Join-Path $RuntimeRoot "state"
    New-Item -ItemType Directory -Force -Path $stateDir | Out-Null
    $path = Get-RuntimeStatePath -RuntimeRoot $RuntimeRoot
    $json = $State | ConvertTo-Json -Depth 10
    [System.IO.File]::WriteAllText($path, $json, (New-Object System.Text.UTF8Encoding($false)))
}

function New-HexSecret {
    param([int]$Bytes = 24)
    $buf = New-Object byte[] $Bytes
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $rng.GetBytes($buf)
        return ([BitConverter]::ToString($buf).Replace("-", ""))
    } finally {
        $rng.Dispose()
    }
}

function Test-ProtectedPort {
    param([int]$Port)
    return ($Port -in @(5434, 5435, 8088))
}

function Get-ListeningPortOwners {
    param([int[]]$Ports)
    $results = @()
    $conns = Get-NetTCPConnection -State Listen -ErrorAction SilentlyContinue | Where-Object { $_.LocalPort -in $Ports }
    foreach ($c in $conns) {
        $proc = Get-Process -Id $c.OwningProcess -ErrorAction SilentlyContinue
        $name = if ($proc) { $proc.ProcessName } else { "unknown" }
        $results += [pscustomobject]@{
            Port         = [int]$c.LocalPort
            LocalAddress = [string]$c.LocalAddress
            Pid          = [int]$c.OwningProcess
            ProcessName  = $name
        }
    }
    return $results
}

function Assert-PortsAvailable {
    param(
        [Parameter(Mandatory = $true)][int[]]$Ports,
        [int[]]$KnownOwnedPids = @()
    )
    foreach ($p in $Ports) {
        if (Test-ProtectedPort -Port $p) {
            throw (New-RuntimeFailure -Category "PORT_CONFLICT" -Message "Refusing to use protected port $p.")
        }
    }
    $listeners = @(Get-ListeningPortOwners -Ports $Ports)
    foreach ($l in $listeners) {
        if ($l.Pid -notin $KnownOwnedPids) {
            throw (New-RuntimeFailure -Category "PORT_CONFLICT" -Message "Port $($l.Port) on $($l.LocalAddress) is already occupied by PID $($l.Pid) ($($l.ProcessName)). Refusing to terminate an unknown listener.")
        }
    }
}

function Test-ResourcePreflight {
    param(
        [Parameter(Mandatory = $true)][string]$RepoRoot,
        [Parameter(Mandatory = $true)][string]$RuntimeRoot,
        [double]$MinDiskFreeGb = 2.0,
        [double]$WarnRamFreeGiB = 3.5,
        [switch]$StrictRamCheck
    )
    $warnings = New-Object System.Collections.Generic.List[string]

    $cRoot = [System.IO.Path]::GetPathRoot([System.IO.Path]::GetFullPath($RepoRoot)).TrimEnd('\', ':')
    $rtRootDrive = [System.IO.Path]::GetPathRoot([System.IO.Path]::GetFullPath($RuntimeRoot)).TrimEnd('\', ':')
    foreach ($drv in @($cRoot, $rtRootDrive) | Select-Object -Unique) {
        $vol = Get-Volume -DriveLetter $drv -ErrorAction SilentlyContinue
        if (-not $vol) {
            throw (New-RuntimeFailure -Category "INSUFFICIENT_RESOURCES" -Message "Drive ${drv}: is not accessible.")
        }
        $freeGb = [math]::Round($vol.SizeRemaining / 1GB, 2)
        if ($freeGb -lt $MinDiskFreeGb) {
            throw (New-RuntimeFailure -Category "INSUFFICIENT_RESOURCES" -Message "Insufficient free disk space on ${drv}: ($freeGb GB free; need >= $MinDiskFreeGb GB).")
        }
        if ($freeGb -lt 5.0) {
            $warnings.Add("Low disk space on ${drv}: ($freeGb GB free).")
        }
    }

    $os = Get-CimInstance Win32_OperatingSystem
    $freeRamGiB = [math]::Round($os.FreePhysicalMemory / 1MB, 2)
    $freePageGiB = [math]::Round($os.FreeSpaceInPagingFiles / 1MB, 2)
    if ($freeRamGiB -lt $WarnRamFreeGiB) {
        $msg = "Low free physical RAM headroom ($freeRamGiB GiB physical free, $freePageGiB GiB pagefile free; >= $WarnRamFreeGiB GiB preferred). User applications will NOT be terminated."
        if ($StrictRamCheck) {
            throw (New-RuntimeFailure -Category "INSUFFICIENT_RESOURCES" -Message $msg)
        }
        if ($freeRamGiB -lt 0.45 -and $freePageGiB -lt 2.0) {
            throw (New-RuntimeFailure -Category "INSUFFICIENT_RESOURCES" -Message "Critically low RAM and pagefile ($freeRamGiB GiB / $freePageGiB GiB).")
        }
        $warnings.Add($msg)
    }

    return [pscustomobject]@{
        FreePhysicalRamGiB = $freeRamGiB
        FreePageFileGiB    = $freePageGiB
        Warnings           = @($warnings)
    }
}

function Test-ModelBundleIntegrity {
    param(
        [Parameter(Mandatory = $true)][string]$BundlesRoot,
        [Parameter(Mandatory = $true)][string]$BundleId,
        [string]$ExpectedBundleSha256 = "",
        [string]$ExpectedCalibratorSha256 = ""
    )
    if ($BundleId -match '(\.\.|[\\/:\x00-\x1f])') {
        throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "Unsafe bundle ID: $BundleId")
    }
    $bundleDir = Join-Path $BundlesRoot $BundleId
    $reparse = Test-ReparsePointInPath -FullPath $bundleDir
    if ($reparse) {
        throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "Unsafe reparse point in bundle path: $reparse")
    }
    $manifestPath = Join-Path $bundleDir "bundle_manifest.json"
    if (-not (Test-Path -LiteralPath $manifestPath)) {
        throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "Missing frozen model manifest: $manifestPath")
    }
    try {
        $manifest = Get-Content -LiteralPath $manifestPath -Raw -Encoding UTF8 | ConvertFrom-Json
    } catch {
        throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "Malformed JSON in bundle_manifest.json: $($_.Exception.Message)")
    }
    if ($manifest.bundle_id -ne $BundleId) {
        throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "Bundle ID mismatch: expected $BundleId, got $($manifest.bundle_id).")
    }
    if (-not $manifest.runtime_inference_enabled) {
        throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "Bundle $BundleId has runtime_inference_enabled=false.")
    }

    $expBundleSha = if ($ExpectedBundleSha256) { $ExpectedBundleSha256.ToLowerInvariant() } elseif ($BundleId -eq $script:P6bExpectedBundleId) { $script:P6bExpectedBundleSha256 } else { "" }
    $expCalSha = if ($ExpectedCalibratorSha256) { $ExpectedCalibratorSha256.ToLowerInvariant() } elseif ($BundleId -eq $script:P6bExpectedBundleId) { $script:P6bExpectedCalibratorSha256 } else { "" }

    $actualBundleSha = ([string]$manifest.bundle_sha256).ToLowerInvariant()
    if ($expBundleSha -and ($actualBundleSha -ne $expBundleSha)) {
        throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "Bundle SHA-256 commitment mismatch: expected $expBundleSha, got $actualBundleSha.")
    }
    if ($BundleId -eq $script:P6bExpectedBundleId -and ([string]$manifest.bundle_version) -ne $script:P6bExpectedVersion) {
        throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "Bundle version mismatch: expected $script:P6bExpectedVersion, got $($manifest.bundle_version).")
    }

    $artifacts = @($manifest.artifacts)
    if ($artifacts.Count -eq 0) {
        throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "Bundle manifest declares zero artifacts.")
    }
    $seenRel = New-Object "System.Collections.Generic.HashSet[string]" ([System.StringComparer]::Ordinal)
    $pairsList = New-Object System.Collections.Generic.List[object]
    foreach ($art in $artifacts) {
        $rel = [string]$art.relative_path
        if ([string]::IsNullOrWhiteSpace($rel) -or $rel.Contains("..") -or $rel.Contains(":") -or $rel.Contains("\") -or [System.IO.Path]::IsPathRooted($rel)) {
            throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "Unsafe relative_path in bundle manifest: $rel")
        }
        if ($rel.ToLowerInvariant() -match '\.(pkl|pickle|joblib)$') {
            throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "Forbidden pickle/joblib artifact in bundle manifest: $rel")
        }
        if (-not $seenRel.Add($rel)) {
            throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "Duplicate relative_path in bundle manifest: $rel")
        }
        $target = Join-Path $bundleDir ($rel -replace '/', '\')
        if (-not (Test-Path -LiteralPath $target)) {
            throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "Missing bundle artifact file: $rel")
        }
        $targetReparse = Test-ReparsePointInPath -FullPath $target
        if ($targetReparse) {
            throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "Unsafe reparse point in artifact file: $rel")
        }
        $actualSize = (Get-Item -LiteralPath $target).Length
        $sizeProp = if ($art.PSObject.Properties.Name -contains "byte_size") { "byte_size" } elseif ($art.PSObject.Properties.Name -contains "size_bytes") { "size_bytes" } else { "" }
        if (-not $sizeProp) {
            throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "Missing byte_size in bundle manifest for artifact: $rel")
        }
        if ($actualSize -ne [long]$art.$sizeProp) {
            throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "Size mismatch for artifact ${rel}: expected $($art.$sizeProp), got $actualSize")
        }
        $actual = (Get-FileHash -LiteralPath $target -Algorithm SHA256).Hash.ToLowerInvariant()
        $expected = ([string]$art.sha256).ToLowerInvariant()
        if ($actual -ne $expected) {
            throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "SHA-256 mismatch for artifact ${rel}: expected $expected, got $actual")
        }
        $pairsList.Add([pscustomobject]@{ Rel = $rel; Sha = $actual })
    }

    # Recompute canonical bundle_sha256 matching bundle.py compute_bundle_commitment_sha256()
    $sortedPairs = @($pairsList | Sort-Object -Property @{ Expression = { $_.Rel } }, @{ Expression = { $_.Sha } })
    $canonParts = @($sortedPairs | ForEach-Object {
        $escRel = ($_.Rel -replace '\\', '\\' -replace '"', '\"')
        '["' + $escRel + '","' + $_.Sha + '"]'
    })
    $canonJson = "[" + ($canonParts -join ",") + "]"
    $bundleHashObj = [System.Security.Cryptography.SHA256]::Create()
    try {
        $recomputedBundleSha = ([BitConverter]::ToString($bundleHashObj.ComputeHash([System.Text.Encoding]::UTF8.GetBytes($canonJson))) -replace '-', '').ToLowerInvariant()
    } finally {
        $bundleHashObj.Dispose()
    }
    if ($recomputedBundleSha -ne $actualBundleSha) {
        throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "Recomputed canonical bundle_sha256 ($recomputedBundleSha) does not match manifest ($actualBundleSha).")
    }

    # Verify canonical 4-fold calibrator commitment hash (matches V6 & inference_engine.py); fail closed if missing
    $calSha = ""
    $hasFolds = ($manifest.PSObject.Properties.Name -contains "fold_pipelines")
    if ($expCalSha -and (-not $hasFolds)) {
        throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "Bundle manifest is missing required fold_pipelines for calibrator verification.")
    }
    if ($hasFolds) {
        $folds = @($manifest.fold_pipelines)
        if ($expCalSha -and $folds.Count -ne 4) {
            throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "Expected 4 fold_pipelines entries for $BundleId, got $($folds.Count).")
        }
        $calList = @($folds | ForEach-Object { ([string]$_.calibrator_payload_sha256).ToLowerInvariant() })
        $calJson = "[" + (($calList | ForEach-Object { '"' + $_ + '"' }) -join ",") + "]"
        $sha = [System.Security.Cryptography.SHA256]::Create()
        try {
            $calSha = ([BitConverter]::ToString($sha.ComputeHash([System.Text.Encoding]::UTF8.GetBytes($calJson))) -replace '-', '').ToLowerInvariant()
        } finally {
            $sha.Dispose()
        }
        if ($expCalSha -and ($calSha -ne $expCalSha)) {
            throw (New-RuntimeFailure -Category "MODEL_ARTIFACT_ERROR" -Message "Calibrator commitment SHA-256 mismatch: expected $expCalSha, got $calSha.")
        }
    }

    return [pscustomobject]@{
        BundleId         = [string]$manifest.bundle_id
        BundleVersion    = [string]$manifest.bundle_version
        BundleSha256     = $actualBundleSha
        CalibratorSha256 = $calSha
        ArtifactCount    = $artifacts.Count
        Verified         = $true
    }
}

function Test-OwnedProcessMatch {
    param(
        [Parameter(Mandatory = $true)]$RecordedProcess,
        $LiveWmiProcess
    )
    if (-not $LiveWmiProcess) {
        return [pscustomobject]@{ Alive = $false; Owned = $false; Reason = "Process already exited" }
    }
    $liveBase = [System.IO.Path]::GetFileNameWithoutExtension([string]$LiveWmiProcess.Name)
    $expBase = [System.IO.Path]::GetFileNameWithoutExtension([string]$RecordedProcess.processName)
    if (-not $liveBase.Equals($expBase, [System.StringComparison]::OrdinalIgnoreCase)) {
        return [pscustomobject]@{ Alive = $true; Owned = $false; Reason = "Process name mismatch ($($LiveWmiProcess.Name) vs $($RecordedProcess.processName))" }
    }
    $recStart = [DateTimeOffset]::Parse([string]$RecordedProcess.processStartTimeUtc).UtcDateTime
    $liveStart = ([DateTime]$LiveWmiProcess.CreationDate).ToUniversalTime()
    $deltaSec = [math]::Abs(($liveStart - $recStart).TotalSeconds)
    if ($deltaSec -gt 5.0) {
        return [pscustomobject]@{ Alive = $true; Owned = $false; Reason = "PID start time mismatch (${deltaSec}s drift)" }
    }
    $cmd = [string]$LiveWmiProcess.CommandLine
    $frag = [string]$RecordedProcess.commandLineFragment
    if ($frag -and ($cmd -notlike "*$frag*")) {
        return [pscustomobject]@{ Alive = $true; Owned = $false; Reason = "CommandLine mismatch for PID $($RecordedProcess.pid)" }
    }
    return [pscustomobject]@{ Alive = $true; Owned = $true; Reason = "Verified owner" }
}

function Stop-OwnedProcessGracefully {
    param(
        [Parameter(Mandatory = $true)]$RecordedProcess,
        [int]$GraceSeconds = 12,
        [switch]$ForceEmergency
    )
    $pidInt = [int]$RecordedProcess.pid
    $wmi = Get-CimInstance Win32_Process -Filter "ProcessId=$pidInt" -ErrorAction SilentlyContinue
    $match = Test-OwnedProcessMatch -RecordedProcess $RecordedProcess -LiveWmiProcess $wmi
    if (-not $match.Alive) {
        return [pscustomobject]@{ Stopped = $true; Owned = $true; Method = "ALREADY_STOPPED"; Reason = "Process already exited" }
    }
    if (-not $match.Owned) {
        return [pscustomobject]@{ Stopped = $false; Owned = $false; Method = "OWNERSHIP_MISMATCH"; Reason = $match.Reason }
    }

    # Attempt 1: gentle CloseMainWindow (never forced)
    $proc = Get-Process -Id $pidInt -ErrorAction SilentlyContinue
    if ($proc -and $proc.MainWindowHandle -ne [IntPtr]::Zero) {
        try { [void]$proc.CloseMainWindow() } catch {}
    }

    # Attempt 2: non-forced taskkill (WM_CLOSE)
    if (-not $ForceEmergency) {
        try { & taskkill /PID $pidInt 2>$null | Out-Null } catch {}
    }

    # Attempt 3: targeted Win32 CTRL_C_EVENT ONLY via an isolated helper process,
    # using the ALREADY-VERIFIED child PID (never an unverified launcher PID that could have been recycled!).
    $hasOwnConsole = ($RecordedProcess.PSObject.Properties.Name -contains "createdNewProcessGroup") -and [bool]$RecordedProcess.createdNewProcessGroup
    if ($hasOwnConsole) {
        $earlyCheck = Get-CimInstance Win32_Process -Filter "ProcessId=$pidInt" -ErrorAction SilentlyContinue
        if ((Test-OwnedProcessMatch -RecordedProcess $RecordedProcess -LiveWmiProcess $earlyCheck).Owned) {
            try { Send-IsolatedCtrlBreak -ProcessGroupId ([uint32]$pidInt) -CtrlEvent 0 } catch {}
        }
    }

    # Wait gracefully for exit
    $deadline = (Get-Date).AddSeconds($GraceSeconds)
    while ((Get-Date) -lt $deadline) {
        $check = Get-CimInstance Win32_Process -Filter "ProcessId=$pidInt" -ErrorAction SilentlyContinue
        if (-not $check) {
            return [pscustomobject]@{ Stopped = $true; Owned = $true; Method = "GRACEFUL"; Reason = "Exited cleanly" }
        }
        Start-Sleep -Milliseconds 250
    }

    if ($ForceEmergency) {
        # Only executed when operator explicitly passes -ForceEmergency; re-verify ownership first
        $recheck = Get-CimInstance Win32_Process -Filter "ProcessId=$pidInt" -ErrorAction SilentlyContinue
        $reMatch = Test-OwnedProcessMatch -RecordedProcess $RecordedProcess -LiveWmiProcess $recheck
        if (-not $reMatch.Alive) {
            return [pscustomobject]@{ Stopped = $true; Owned = $true; Method = "GRACEFUL"; Reason = "Exited cleanly" }
        }
        if (-not $reMatch.Owned) {
            return [pscustomobject]@{ Stopped = $false; Owned = $false; Method = "OWNERSHIP_MISMATCH"; Reason = $reMatch.Reason }
        }
        Stop-Process -Id $pidInt -Force -ErrorAction Stop
        Start-Sleep -Milliseconds 400
        $after = Get-CimInstance Win32_Process -Filter "ProcessId=$pidInt" -ErrorAction SilentlyContinue
        if (-not $after) {
            return [pscustomobject]@{ Stopped = $true; Owned = $true; Method = "FORCE_EMERGENCY"; Reason = "Terminated via explicit -ForceEmergency" }
        }
    }

    return [pscustomobject]@{
        Stopped = $false
        Owned   = $true
        Method  = "GRACEFUL_TIMEOUT"
        Reason  = "Owned PID $pidInt ($($RecordedProcess.role)) did not exit within ${GraceSeconds}s. Database teardown and secret removal aborted to preserve consistency."
    }
}

function Wait-HttpEndpoint {
    param(
        [Parameter(Mandatory = $true)][string]$Url,
        [hashtable]$Headers = @{},
        [int]$TimeoutSeconds = 90,
        [Parameter(Mandatory = $true)][string]$ServiceLabel,
        $ProcessObject = $null
    )
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    $lastErr = ""
    while ((Get-Date) -lt $deadline) {
        if ($ProcessObject -and $ProcessObject.HasExited) {
            throw (New-RuntimeFailure -Category "SERVICE_HEALTH_ERROR" -Message "$ServiceLabel exited prematurely with code $($ProcessObject.ExitCode) before passing health check ($Url).")
        }
        try {
            $resp = Invoke-RestMethod -Uri $Url -Headers $Headers -TimeoutSec 5 -ErrorAction Stop
            return $resp
        } catch {
            $lastErr = $_.Exception.Message
            Start-Sleep -Seconds 1
        }
    }
    throw (New-RuntimeFailure -Category "SERVICE_HEALTH_ERROR" -Message "$ServiceLabel failed health check at $Url within ${TimeoutSeconds}s ($lastErr).")
}

function Remove-DisposableSmokeStorage {
    param(
        [Parameter(Mandatory = $true)][string]$StorageRoot,
        [Parameter(Mandatory = $true)][string]$ExpectedRuntimeRoot,
        [Parameter(Mandatory = $true)][string]$RepoRoot,
        [Parameter(Mandatory = $true)][string]$ExpectedDbName,
        [string]$ExpectedContainerName = ""
    )
    if ([string]::IsNullOrWhiteSpace($StorageRoot) -or
        [string]::IsNullOrWhiteSpace($ExpectedRuntimeRoot) -or
        [string]::IsNullOrWhiteSpace($ExpectedDbName)) {
        throw (New-RuntimeFailure -Category "SMOKE_CLEANUP_REFUSED" -Message "StorageRoot, ExpectedRuntimeRoot, and ExpectedDbName are required for disposable smoke cleanup.")
    }

    $resolvedRuntime = Resolve-ApprovedLocalPath -CandidatePath $ExpectedRuntimeRoot -RepoRoot $RepoRoot -Label "ExpectedRuntimeRoot"
    $resolvedStorage = Resolve-ApprovedLocalPath -CandidatePath $StorageRoot -RepoRoot $RepoRoot -Label "SmokeStorageRoot"

    foreach ($p in @($resolvedRuntime, $resolvedStorage)) {
        $normCheck = "\" + $p.Trim('\') + "\"
        if ($normCheck -match '(?i)\\(uat_runtime|local_runtime|app_storage)\\') {
            throw (New-RuntimeFailure -Category "SMOKE_CLEANUP_REFUSED" -Message "Refusing disposable smoke cleanup targeting protected persistent path: $p")
        }
    }

    $expectedParent = [System.IO.Path]::GetFullPath((Join-Path $resolvedRuntime "r")).TrimEnd('\')
    $actualParent = [System.IO.Path]::GetDirectoryName($resolvedStorage).TrimEnd('\')
    $leaf = [System.IO.Path]::GetFileName($resolvedStorage)
    if (-not $actualParent.Equals($expectedParent, [System.StringComparison]::OrdinalIgnoreCase)) {
        throw (New-RuntimeFailure -Category "SMOKE_CLEANUP_REFUSED" -Message "Smoke storage path ($resolvedStorage) is not a direct child of expected smoke root ($expectedParent).")
    }
    if ($leaf -cnotmatch '^[0-9a-f]{8}$') {
        throw (New-RuntimeFailure -Category "SMOKE_CLEANUP_REFUSED" -Message "Smoke storage leaf '$leaf' does not match required 8-hex pattern '^[0-9a-f]{8}$'.")
    }

    if (-not (Test-Path -LiteralPath $resolvedStorage)) {
        return [pscustomobject]@{
            Removed       = $false
            AlreadyAbsent = $true
            Path          = $resolvedStorage
            Reason        = "Disposable smoke storage already absent (idempotent)."
        }
    }

    # Explicit non-following BFS scan to reject any reparse point (symlink/junction) anywhere in the subtree
    $queue = New-Object "System.Collections.Generic.Queue[string]"
    $queue.Enqueue($resolvedStorage)
    while ($queue.Count -gt 0) {
        $cur = $queue.Dequeue()
        $item = Get-Item -LiteralPath $cur -Force -ErrorAction Stop
        if (($item.Attributes -band [System.IO.FileAttributes]::ReparsePoint) -ne 0) {
            throw (New-RuntimeFailure -Category "SMOKE_CLEANUP_REFUSED" -Message "Refusing to delete smoke storage containing reparse point / symlink / junction at: $cur")
        }
        if ($item.PSIsContainer) {
            foreach ($entry in [System.IO.Directory]::GetFileSystemEntries($cur)) {
                $queue.Enqueue($entry)
            }
        }
    }

    # Require an explicit, valid disposable-smoke ownership marker matching dbName (and containerName if provided)
    $marker = Test-StorageOwnershipMarker -StorageRoot $resolvedStorage -ExpectedMode "disposable-smoke" -ExpectedDbName $ExpectedDbName
    if (-not $marker) {
        throw (New-RuntimeFailure -Category "STORAGE_OWNERSHIP_MISMATCH" -Message "Refusing to remove $resolvedStorage without a valid .somnisense-storage-owner.json marker.")
    }
    if ($ExpectedContainerName -and ([string]$marker.containerName -ne $ExpectedContainerName)) {
        throw (New-RuntimeFailure -Category "STORAGE_OWNERSHIP_MISMATCH" -Message "Smoke storage container mismatch at ${resolvedStorage}: marker='$($marker.containerName)', expected='$ExpectedContainerName'.")
    }

    try {
        Remove-Item -LiteralPath $resolvedStorage -Recurse -Force -ErrorAction Stop
    } catch {
        throw (New-RuntimeFailure -Category "SMOKE_CLEANUP_FAILED" -Message "Failed removing disposable smoke storage at ${resolvedStorage}: $($_.Exception.Message)")
    }

    if (Test-Path -LiteralPath $resolvedStorage) {
        throw (New-RuntimeFailure -Category "SMOKE_CLEANUP_FAILED" -Message "Disposable smoke storage still exists after removal attempt: $resolvedStorage")
    }

    return [pscustomobject]@{
        Removed       = $true
        AlreadyAbsent = $false
        Path          = $resolvedStorage
        Reason        = "Removed owned disposable smoke storage."
    }
}

Export-ModuleMember -Function `
    New-RuntimeFailure, Resolve-RepoRoot, Test-ReparsePointInPath, Resolve-ApprovedLocalPath, `
    Get-DefaultRuntimeRoot, Get-DefaultBundlesRoot, `
    Write-ProtectedSecretFile, Test-ProtectedSecretFileAcl, `
    Write-StorageOwnershipMarker, Test-StorageOwnershipMarker, Remove-DisposableSmokeStorage, `
    Get-RuntimeStatePath, Read-RuntimeState, Save-RuntimeState, New-HexSecret, `
    Test-ProtectedPort, Get-ListeningPortOwners, Assert-PortsAvailable, `
    Test-ResourcePreflight, Test-ModelBundleIntegrity, Test-OwnedProcessMatch, `
    Start-IsolatedProcessGroup, Send-IsolatedCtrlBreak, `
    Stop-OwnedProcessGracefully, Wait-HttpEndpoint
