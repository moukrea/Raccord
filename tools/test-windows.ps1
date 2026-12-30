# Native Windows tests. Build a fake adb.exe in a private directory and record its arguments.
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$Work = Join-Path ([System.IO.Path]::GetTempPath()) ("Raccord test " + [guid]::NewGuid())
$Tools = Join-Path $Work 'platform-tools'
$Record = Join-Path $Work 'record.txt'
$Script = Join-Path $Work 'setup-tv.ps1'
$Apk = Join-Path $Work 'raccord.apk'
$Source = @'
using System;
using System.IO;
public static class AdbRecorder {
  public static int Main(string[] args) {
    var request = string.Join(" ", args);
    File.AppendAllText(Environment.GetEnvironmentVariable("RECORD"), request + "\n");
    const string prefix = "-P 5049 -s emulator-5566 ";
    if (!request.StartsWith(prefix)) return 99;
    string cmd = request.Substring(prefix.Length);
    if (cmd == "get-state") Console.WriteLine("device");
    else if (cmd == "get-serialno") Console.WriteLine("emulator-5566");
    else if (cmd == "shell am get-current-user") Console.WriteLine("10");
    else if (cmd == "shell getprop ro.build.version.sdk") Console.WriteLine("30");
    else if (cmd == "shell pm list features") Console.WriteLine("feature:android.software.leanback");
    else if (cmd == "shell dumpsys package dev.cadence.companion")
      Console.WriteLine("Package [dev.cadence.companion] (test):\n  android.permission.DUMP");
    else if (cmd.StartsWith("install --user 10 -r ") && cmd.EndsWith("raccord.apk"))
      Console.WriteLine(Environment.GetEnvironmentVariable("RESULT") ?? "Success");
    else if (!cmd.StartsWith("shell pm grant ") && !cmd.StartsWith("shell pm revoke ") &&
             !cmd.StartsWith("shell appops set ") && !cmd.StartsWith("shell am force-stop ")) return 98;
    return 0;
  }
}
'@
function Test-RaccordStep {
    param([string] $Runtime, [string] $Mode, [bool] $ShouldWork, [string] $Require, [string] $Forbid)
    [IO.File]::WriteAllText($Record, '')
    # In 5.1 a redirected stderr becomes a terminating NativeCommandError for expected failures.
    # Let the child own stderr, then assert the process exit status and the recorded calls.
    $Arguments = '-NoLogo -NoProfile -NonInteractive -File "' + $Script + '" -Serial emulator-5566 -Mode ' + $Mode
    $Diagnostics = Join-Path $Work 'stderr.txt'
    $Child = Start-Process -FilePath $Runtime -ArgumentList $Arguments -PassThru -NoNewWindow -Wait `
        -RedirectStandardOutput (Join-Path $Work 'stdout.txt') -RedirectStandardError $Diagnostics
    if (($Child.ExitCode -eq 0) -ne $ShouldWork) {
        Get-Content -LiteralPath $Diagnostics
        throw "$Runtime $Mode returned $($Child.ExitCode)"
    }
    $Commands = [IO.File]::ReadAllText($Record)
    if ($Require -and $Commands -notmatch $Require) { throw "$Runtime $Mode missing command" }
    if ($Forbid -and $Commands -match $Forbid) { throw "$Runtime $Mode unexpected command" }
}
try {
    New-Item -ItemType Directory -Path $Tools -Force | Out-Null
    Copy-Item -LiteralPath 'scripts/setup-tv.ps1' -Destination $Script
    $Bootstrap = Join-Path $Work 'install.ps1'
    python scripts/windows.py $Bootstrap
    if ($LASTEXITCODE -ne 0) { throw 'Windows installer build failed' }
    Add-Type -TypeDefinition $Source -OutputAssembly (Join-Path $Tools 'adb.exe') -OutputType ConsoleApplication
    $env:RECORD = $Record
    $env:ANDROID_ADB_SERVER_PORT = '5049'
    foreach ($Runtime in 'powershell.exe','pwsh.exe') {
        [IO.File]::WriteAllText($Apk, 'test')
        $Hash = (Get-FileHash -LiteralPath $Apk -Algorithm SHA256).Hash.ToLowerInvariant()
        [IO.File]::WriteAllText((Join-Path $Work 'SHA256SUMS'), "$Hash  raccord.apk")
        $env:RESULT = 'Success'
        Test-RaccordStep $Runtime 'install' $true 'install --user 10' 'pm grant|appops'
        Test-RaccordStep $Runtime 'observe' $true 'pm grant .*DUMP' 'appops'
        Test-RaccordStep $Runtime 'auto' $true 'SYSTEM_ALERT_WINDOW allow' 'revoke'
        Test-RaccordStep $Runtime 'revoke' $true 'pm revoke .*DUMP' 'install'
        $env:RESULT = 'Failure'
        Test-RaccordStep $Runtime 'auto' $false 'install --user 10' 'pm grant|appops'
        [IO.File]::WriteAllText($Apk, 'changed')
        Test-RaccordStep $Runtime 'auto' $false '' '.'
        & $Runtime -NoLogo -NoProfile -NonInteractive -File .\tools\test-bootstrap.ps1 -Work $Work -Bootstrap $Bootstrap
        if ($LASTEXITCODE -ne 0) { throw "Bootstrap test failed in $Runtime" }
        & $Runtime -NoLogo -NoProfile -NonInteractive -File .\tools\test-google.ps1 -Work $Work -Bootstrap $Bootstrap
        if ($LASTEXITCODE -ne 0) { throw "Tools download test failed in $Runtime" }
        Write-Host "PASS $Runtime install, observe, auto, revoke, failure, checksum"
    }
} finally {
    if (Test-Path -LiteralPath $Work) { Remove-Item -LiteralPath $Work -Recurse -Force }
}
exit 0
