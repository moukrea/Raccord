# The test passes a fake adb and replaces HTTP with copies from a temporary release.
param([string] $Work, [string] $Bootstrap)
$ErrorActionPreference = 'Stop'
$env:PATH = (Join-Path $Work 'platform-tools') + [IO.Path]::PathSeparator + $env:PATH
$Record = Join-Path $Work 'record.txt'
$env:RECORD = $Record
$env:ANDROID_ADB_SERVER_PORT = '5049'
$env:RESULT = 'Success'
$Adb = Get-Command adb -CommandType Application | Select-Object -First 1
if (-not $Adb.Source.StartsWith((Join-Path $Work 'platform-tools'))) { throw 'Expected the test recorder' }
function Invoke-WebRequest {
    param([string] $Uri, [string] $OutFile, [switch] $UseBasicParsing)
    $Name = [IO.Path]::GetFileName($OutFile)
    if ($Uri -ne "https://github.com/moukrea/Raccord/releases/latest/download/$Name") { throw 'Unexpected URL' }
    Copy-Item -LiteralPath (Join-Path $Work $Name) -Destination $OutFile
}
$Apk = Join-Path $Work 'raccord.apk'
[IO.File]::WriteAllText($Apk, 'test')
$Hashes = foreach ($Name in @('raccord.apk')) {
    $Hash = (Get-FileHash -LiteralPath (Join-Path $Work $Name) -Algorithm SHA256).Hash.ToLowerInvariant()
    "$Hash  $Name"
}
[IO.File]::WriteAllLines((Join-Path $Work 'SHA256SUMS'), [string[]]$Hashes)
[IO.File]::WriteAllText($Record, '')
# The same content is also used as a single online command. Request French and
# cancel at the first menu to verify it never tries to execute a second script.
$Answers = [Collections.Queue]::new()
$Answers.Enqueue('F')
$Answers.Enqueue('')
function Read-Host {
    param([string] $Prompt)
    if ($Answers.Count -eq 1 -and $Prompt -notmatch 'Tape 1, 2, 3 ou 4') { throw 'Language choice failed' }
    return $Answers.Dequeue()
}
$Text = [Text.Encoding]::UTF8.GetString([IO.File]::ReadAllBytes($Bootstrap))
& ([ScriptBlock]::Create($Text))
if ($Answers.Count -ne 0 -or (Get-Item -LiteralPath $Record).Length) { throw 'Interactive cancellation failed' }
& $Bootstrap -Serial emulator-5566 -Mode install
if ([IO.File]::ReadAllText($Record) -notmatch 'install --user 10') { throw 'Bootstrap failed to install' }
[IO.File]::WriteAllText($Record, '')
[IO.File]::AppendAllText($Apk, 'changed')
try {
    & $Bootstrap -Serial emulator-5566 -Mode auto
    throw 'Modified APK was accepted'
} catch {
    if ($_.Exception.Message -notmatch 'Checksum mismatch for raccord.apk') { throw }
}
if ((Get-Item -LiteralPath $Record).Length -ne 0) { throw 'ADB was called for a modified download' }
Write-Host "PASS $($PSVersionTable.PSVersion) verified bootstrap and rejected a corrupt download"
