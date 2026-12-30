# Windows PowerShell 5.1 and PowerShell 7. Always require the exact TV identifier.
[CmdletBinding()]
param(
    [string] $Serial,
    [ValidateSet("guide", "auto", "install", "observe", "revoke")]
    [string] $Mode = "guide"
)
$ErrorActionPreference = "Stop"
Set-StrictMode -Version 2
$Port = if ($env:ANDROID_ADB_SERVER_PORT) { [int]$env:ANDROID_ADB_SERVER_PORT } else { 5037 }
$Adb = Join-Path $PSScriptRoot "platform-tools/adb.exe"
if (-not (Test-Path -LiteralPath $Adb -PathType Leaf)) {
    $Command = Get-Command adb -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $Command) {
        throw "Install Android SDK Platform-Tools. Place the platform-tools folder next to this script. https://developer.android.com/tools/releases/platform-tools"
    }
    $Adb = $Command.Source
}
$Package = "dev.cadence.companion"

function Invoke-RaccordAdb {
    & $Adb -P $Port @args
    if ($LASTEXITCODE -ne 0) { throw "ADB failed. Check the TV connection and authorization." }
}
function Invoke-RaccordTv {
    Invoke-RaccordAdb -s $Serial @args
}
function Read-RaccordEndpoint {
    param([string] $Prompt)
    $Endpoint = Read-Host $Prompt
    if ($Endpoint -and $Endpoint -notmatch '^[a-zA-Z0-9][a-zA-Z0-9._-]*:[0-9]{1,5}$') {
        throw "Use the exact IP:port shown on the TV."
    }
    return $Endpoint
}

if ($Mode -eq "guide") {
    Write-Host "1/4  On the TV, open Settings > System > About. Press Build seven times."
    Write-Host "     Under Developer options, enable USB or wireless debugging on a trusted network."
    Write-Host "2/4  Connect a USB data cable or use the exact addresses displayed by your TV."
    $Pair = Read-RaccordEndpoint "Pairing IP:port, or press Enter if no code is shown"
    if ($Pair) { Invoke-RaccordAdb pair $Pair }
    $Address = Read-RaccordEndpoint "Connection IP:port, or press Enter for USB or an existing connection"
    if ($Address) { Invoke-RaccordAdb connect $Address }
    Write-Host "3/4  On your TV, approve only the prompt from this computer."
    Invoke-RaccordAdb devices
    Write-Host "Automatic matching installs Raccord and grants DUMP (broad diagnostic access)"
    Write-Host "and SYSTEM_ALERT_WINDOW (a one-pixel overlay). No other apps are installed."
    $Serial = Read-Host "Type the full serial of the TV marked device, or press Enter to cancel"
    if (-not $Serial) { Write-Host "Setup cancelled."; return }
    $Mode = "auto"
    Write-Host "4/4  Checking the TV and installing Raccord"
}
if (-not $Serial -or $Serial -eq "SERIAL" -or $Serial -match '^-|\s') {
    throw "Pass the exact TV identifier with -Serial."
}
if ($Mode -ne "revoke") {
    $File = Join-Path $PSScriptRoot "raccord.apk"
    if (-not (Test-Path -LiteralPath $File -PathType Leaf)) {
        $File = Join-Path $PSScriptRoot "../companion/build/raccord.apk"
    }
    if (-not (Test-Path -LiteralPath $File -PathType Leaf)) { throw "raccord.apk is missing." }
    $Sums = Join-Path $PSScriptRoot "SHA256SUMS"
    if (Test-Path -LiteralPath $Sums -PathType Leaf) {
        $Line = @(Get-Content -LiteralPath $Sums | Where-Object { $_ -match '^[a-f0-9]{64}  raccord\.apk$' })
        if ($Line.Count -ne 1 -or $Line[0].Substring(0, 64) -ne (Get-FileHash -LiteralPath $File -Algorithm SHA256).Hash) {
            throw "The APK checksum is missing or incorrect."
        }
    }
}
if ((Invoke-RaccordTv get-state) -ne "device") { throw "TV missing or unauthorized." }
if ((Invoke-RaccordTv get-serialno) -cne $Serial) { throw "Unexpected ADB serial." }
$UserId = Invoke-RaccordTv shell am get-current-user
if ($UserId -notmatch '^\d+$') { throw "Unknown Android user." }
if ($Mode -eq "revoke") {
    $Report = (Invoke-RaccordTv shell dumpsys package $Package) -join [Environment]::NewLine
    if (-not $Report.Contains("Package [$Package]")) { throw "Raccord was not found. No permissions changed." }
    if ($Report -match '(?m)^\s*android\.permission\.DUMP(:|\s|$)') {
        Invoke-RaccordTv shell am force-stop --user $UserId $Package
        Invoke-RaccordTv shell appops set --user $UserId $Package SYSTEM_ALERT_WINDOW deny
        Invoke-RaccordTv shell pm revoke --user $UserId $Package android.permission.DUMP
    } else {
        Invoke-RaccordTv shell appops set --user $UserId $Package SYSTEM_ALERT_WINDOW deny
    }
    Write-Host "Removed ADB grants."
    return
}
$Sdk = Invoke-RaccordTv shell getprop ro.build.version.sdk
if ($Sdk -notmatch '^\d+$' -or [int]$Sdk -lt 26) { throw "Android 8 or later is required." }
$Features = Invoke-RaccordTv shell pm list features
if (-not ($Features -match '^feature:android\.(software\.leanback|hardware\.type\.television)$')) {
    throw "This device does not advertise Android TV support."
}
$Result = Invoke-RaccordTv install --user $UserId -r $File
Write-Output $Result
if (-not ($Result -match '^Success')) { throw "Installation incomplete. No permissions were granted." }
if ($Mode -in @("observe", "auto")) {
    Invoke-RaccordTv shell pm grant --user $UserId $Package android.permission.DUMP
}
if ($Mode -eq "auto") {
    Invoke-RaccordTv shell appops set --user $UserId $Package SYSTEM_ALERT_WINDOW allow
    Write-Host "Open Raccord and choose Match frame rate. Start at boot is optional."
} else {
    Write-Host "Open Raccord on the TV."
}
Write-Host "You can turn off USB or wireless debugging. The permissions stay in place."
Write-Host "To revoke access, reconnect your TV and run .\setup-tv.ps1 -Serial $Serial -Mode revoke"
