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
    $Folder = Join-Path ([IO.Path]::GetTempPath()) ('raccord-' + [guid]::NewGuid().ToString('N'))
    $Tls = [Net.ServicePointManager]::SecurityProtocol
    try {
        [Net.ServicePointManager]::SecurityProtocol = $Tls -bor [Net.SecurityProtocolType]::Tls12
        New-Item -ItemType Directory -Path $Folder | Out-Null
        Write-Host 'Downloading Raccord from GitHub...'
        foreach ($Name in 'SHA256SUMS', 'raccord.apk') {
            Invoke-WebRequest -UseBasicParsing -Uri "$Base/$Name" -OutFile (Join-Path $Folder $Name)
        }
        $Sums = Get-Content -LiteralPath (Join-Path $Folder 'SHA256SUMS')
        $Line = @($Sums | Where-Object { $_ -match '^[a-f0-9]{64}  raccord[.]apk$' })
        $Hash = (Get-FileHash -LiteralPath (Join-Path $Folder 'raccord.apk') -Algorithm SHA256).Hash
        if ($Line.Count -ne 1 -or $Line[0].Substring(0, 64) -ne $Hash) {
            throw 'Checksum mismatch for raccord.apk. No installation attempted.'
        }
        # Include the portable setup at build time. No second script file to execute.
        & {
            # <SETUP>
        }
    } finally {
        [Net.ServicePointManager]::SecurityProtocol = $Tls
        if (Test-Path -LiteralPath $Folder) { Remove-Item -LiteralPath $Folder -Recurse -Force }
    }
}
