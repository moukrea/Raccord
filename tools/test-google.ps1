# Exercise the generated Windows installer with a local archive and no adb on PATH.
# Stop at connection choice. The placeholder is deliberately not an executable.
param([string] $Work, [string] $Bootstrap)
$ErrorActionPreference = 'Stop'
$TestRoot = Join-Path $Work 'download-test'
$Tools = Join-Path $TestRoot 'platform-tools'
$Inbox = Join-Path $TestRoot 'inbox'
$Zip = Join-Path $TestRoot 'tools.zip'
$Script = Join-Path $TestRoot 'installer.ps1'
New-Item -ItemType Directory -Path $Tools, $Inbox -Force | Out-Null
[IO.File]::WriteAllText((Join-Path $Tools 'adb.exe'), 'test')
Compress-Archive -LiteralPath $Tools -DestinationPath $Zip
$Digest = (Get-FileHash -LiteralPath $Zip -Algorithm SHA256).Hash
$Code = [IO.File]::ReadAllText($Bootstrap)
if (($Code -split '\$Expected = ''[a-f0-9]{64}''').Count -ne 2) { throw 'Expected one pinned tools digest' }
$Code = $Code -replace '[a-f0-9]{64}', $Digest
[IO.File]::WriteAllText($Script, $Code, [Text.UTF8Encoding]::new($true))
$Apk = Join-Path $TestRoot 'raccord.apk'
[IO.File]::WriteAllText($Apk, 'test')
$Hash = (Get-FileHash -LiteralPath $Apk -Algorithm SHA256).Hash.ToLowerInvariant()
[IO.File]::WriteAllText((Join-Path $TestRoot 'SHA256SUMS'), "$Hash  raccord.apk")
function Invoke-WebRequest {
    param([string] $Uri, [string] $OutFile, [switch] $UseBasicParsing)
    $Name = [IO.Path]::GetFileName($OutFile)
    if ($Uri -eq 'https://dl.google.com/android/repository/platform-tools_r37.0.3-win.zip') {
        $Tracker.Downloads++
        Copy-Item -LiteralPath $Zip -Destination $OutFile
    } elseif ($Uri -eq "https://github.com/moukrea/Raccord/releases/latest/download/$Name" -and
              $Name -in @('SHA256SUMS','raccord.apk')) {
        Copy-Item -LiteralPath (Join-Path $TestRoot $Name) -Destination $OutFile
    } else { throw 'Unexpected request' }
}
function Read-Host {
    param([string] $Prompt)
    if ($Tracker.Inputs.Count -eq 0) { throw "More answers requested than expected" }
    return $Tracker.Inputs.Dequeue()
}
$OldPath = $env:PATH
$OldTmp = $env:TMP
$OldTemp = $env:TEMP
$OldTmpDir = $env:TMPDIR
try {
    $env:PATH = $Inbox
    $env:TMP = $Inbox
    $env:TEMP = $Inbox
    $env:TMPDIR = $Inbox
    if (Get-Command adb -CommandType Application -ErrorAction SilentlyContinue) { throw 'Test requires no adb' }
    foreach ($Case in 'decline','verify','corrupt') {
        $Tracker = @{ Downloads=0; Inputs=[Collections.Queue]::new() }
        $Tracker.Inputs.Enqueue('E')
        $Tracker.Inputs.Enqueue('1')
        if ($Case -ne 'decline') { $Tracker.Inputs.Enqueue('1') }
        if ($Case -ne 'corrupt') { $Tracker.Inputs.Enqueue('') }
        if ($Case -eq 'corrupt') { [IO.File]::AppendAllText($Zip, 'changed') }
        try {
            & $Script
            if ($Case -eq 'corrupt') { throw 'Modified Google archive was accepted' }
        } catch {
            if ($Case -ne 'corrupt' -or $_.Exception.Message -notmatch 'Google archive failed verification') { throw }
        }
        if ($Tracker.Inputs.Count -or $Tracker.Downloads -ne [int]($Case -ne 'decline')) {
            throw "Unexpected inputs or downloads for $Case"
        }
        if (Get-ChildItem -LiteralPath $Inbox -Directory -Filter 'raccord-*') { throw 'Temporary files left behind' }
    }
} finally {
    $env:PATH = $OldPath
    $env:TMP = $OldTmp
    $env:TEMP = $OldTemp
    $env:TMPDIR = $OldTmpDir
    Remove-Item -LiteralPath $TestRoot -Recurse -Force
}
Write-Host "PASS $($PSVersionTable.PSVersion) no preinstalled ADB, consent, extraction, integrity check and cleanup"
