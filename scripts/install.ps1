# Windows PowerShell 5.1 and PowerShell 7. Keep settings local to this invocation.
[CmdletBinding()]
param(
    [string] $Serial,
    [ValidateSet("guide", "auto", "install", "observe", "revoke")]
    [string] $Mode = "guide"
)
& {
    $ErrorActionPreference = 'Stop'
    $Base = 'https://github.com/moukrea/Raccord/releases/latest/download'
    if (-not (Get-Command adb -CommandType Application -ErrorAction SilentlyContinue)) {
        throw 'Install Android SDK Platform-Tools and put adb on your PATH. Or place platform-tools next to setup-tv.ps1 in the offline pack. https://developer.android.com/tools/releases/platform-tools'
    }
    $Folder = Join-Path ([IO.Path]::GetTempPath()) ('raccord-' + [guid]::NewGuid().ToString('N'))
    $Tls = [Net.ServicePointManager]::SecurityProtocol
    try {
        [Net.ServicePointManager]::SecurityProtocol = $Tls -bor [Net.SecurityProtocolType]::Tls12
        New-Item -ItemType Directory -Path $Folder | Out-Null
        Write-Host 'Downloading Raccord from GitHub...'
        foreach ($Name in 'SHA256SUMS', 'setup-tv.ps1', 'raccord.apk') {
            Invoke-WebRequest -UseBasicParsing -Uri "$Base/$Name" -OutFile (Join-Path $Folder $Name)
        }
        $Sums = Get-Content -LiteralPath (Join-Path $Folder 'SHA256SUMS')
        foreach ($Name in 'setup-tv.ps1', 'raccord.apk') {
            $Pattern = '^[a-f0-9]{64}  ' + [Regex]::Escape($Name) + '$'
            $Line = @($Sums | Where-Object { $_ -match $Pattern })
            $Hash = (Get-FileHash -LiteralPath (Join-Path $Folder $Name) -Algorithm SHA256).Hash
            if ($Line.Count -ne 1 -or $Line[0].Substring(0, 64) -ne $Hash) {
                throw "Checksum mismatch for $Name. No installation attempted."
            }
        }
        & (Join-Path $Folder 'setup-tv.ps1') -Serial $Serial -Mode $Mode
    } finally {
        [Net.ServicePointManager]::SecurityProtocol = $Tls
        if (Test-Path -LiteralPath $Folder) { Remove-Item -LiteralPath $Folder -Recurse -Force }
    }
}
