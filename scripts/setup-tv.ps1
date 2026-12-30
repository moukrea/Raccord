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
        throw "Installe Android SDK Platform-Tools. Place le dossier platform-tools près de ce script. https://developer.android.com/tools/releases/platform-tools"
    }
    $Adb = $Command.Source
}
$Package = "dev.cadence.companion"

function Invoke-RaccordAdb {
    & $Adb -P $Port @args
    if ($LASTEXITCODE -ne 0) { throw "Échec de la commande ADB. Vérifie la connexion et les autorisations de la TV." }
}
function Invoke-RaccordTv {
    Invoke-RaccordAdb -s $Serial @args
}
function Read-RaccordEndpoint {
    param([string] $Prompt)
    $Endpoint = Read-Host $Prompt
    if ($Endpoint -and $Endpoint -notmatch '^[a-zA-Z0-9][a-zA-Z0-9._-]*:[0-9]{1,5}$') {
        throw "Adresse invalide. Utilise IP:port."
    }
    return $Endpoint
}

if ($Mode -eq "guide") {
    Write-Host "1/4  Sur la TV, ouvre Paramètres, Système, À propos. Appuie 7 fois sur Build."
    Write-Host "     Dans Options pour les développeurs, active le débogage USB ou réseau sur un réseau de confiance."
    Write-Host "2/4  Branche le câble de données ou indique l’adresse exacte montrée par ta TV."
    $Pair = Read-RaccordEndpoint "Adresse IP:port d’association, ou Entrée si aucun code n’est proposé"
    if ($Pair) { Invoke-RaccordAdb pair $Pair }
    $Address = Read-RaccordEndpoint "Adresse IP:port de connexion, ou Entrée pour USB ou TV déjà connectée"
    if ($Address) { Invoke-RaccordAdb connect $Address }
    Write-Host "3/4  Accepte uniquement la demande de ton ordinateur sur la TV."
    Invoke-RaccordAdb devices
    Write-Host "Le mode automatique installe Raccord puis accorde DUMP (diagnostics étendus)"
    Write-Host "et SYSTEM_ALERT_WINDOW (superposition de 1 pixel). Aucun autre APK ne sera installé."
    $Serial = Read-Host "Saisis l’identifiant complet de la TV marquée device, ou Entrée pour annuler"
    if (-not $Serial) { Write-Host "Installation annulée."; return }
    $Mode = "auto"
    Write-Host "4/4  Vérification de la TV et installation de Raccord"
}
if (-not $Serial -or $Serial -eq "SERIAL" -or $Serial -match '^-|\s') {
    throw "Indique le numéro ADB complet de la TV avec -Serial."
}
if ($Mode -ne "revoke") {
    $File = Join-Path $PSScriptRoot "raccord.apk"
    if (-not (Test-Path -LiteralPath $File -PathType Leaf)) {
        $File = Join-Path $PSScriptRoot "../companion/build/raccord.apk"
    }
    if (-not (Test-Path -LiteralPath $File -PathType Leaf)) { throw "raccord.apk introuvable." }
    $Sums = Join-Path $PSScriptRoot "SHA256SUMS"
    if (Test-Path -LiteralPath $Sums -PathType Leaf) {
        $Line = @(Get-Content -LiteralPath $Sums | Where-Object { $_ -match '^[a-f0-9]{64}  raccord\.apk$' })
        if ($Line.Count -ne 1 -or $Line[0].Substring(0, 64) -ne (Get-FileHash -LiteralPath $File -Algorithm SHA256).Hash) {
            throw "Empreinte de l’APK absente ou incorrecte."
        }
    }
}
if ((Invoke-RaccordTv get-state) -ne "device") { throw "TV absente ou non autorisée." }
if ((Invoke-RaccordTv get-serialno) -cne $Serial) { throw "Identifiant ADB inexact." }
$UserId = Invoke-RaccordTv shell am get-current-user
if ($UserId -notmatch '^\d+$') { throw "Profil Android inconnu." }
if ($Mode -eq "revoke") {
    $Report = (Invoke-RaccordTv shell dumpsys package $Package) -join [Environment]::NewLine
    if (-not $Report.Contains("Package [$Package]")) { throw "Raccord introuvable. Aucun accès modifié." }
    if ($Report -match '(?m)^\s*android\.permission\.DUMP(:|\s|$)') {
        Invoke-RaccordTv shell am force-stop --user $UserId $Package
        Invoke-RaccordTv shell appops set --user $UserId $Package SYSTEM_ALERT_WINDOW deny
        Invoke-RaccordTv shell pm revoke --user $UserId $Package android.permission.DUMP
    } else {
        Invoke-RaccordTv shell appops set --user $UserId $Package SYSTEM_ALERT_WINDOW deny
    }
    Write-Host "Accès ADB retirés."
    return
}
$Sdk = Invoke-RaccordTv shell getprop ro.build.version.sdk
if ($Sdk -notmatch '^\d+$' -or [int]$Sdk -lt 26) { throw "Android 8 ou plus récent requis." }
$Features = Invoke-RaccordTv shell pm list features
if (-not ($Features -match '^feature:android\.(software\.leanback|hardware\.type\.television)$')) {
    throw "Appareil non identifié comme Android TV."
}
$Result = Invoke-RaccordTv install --user $UserId -r $File
Write-Output $Result
if (-not ($Result -match '^Success')) { throw "Installation incomplète. Aucun accès accordé." }
if ($Mode -in @("observe", "auto")) {
    Invoke-RaccordTv shell pm grant --user $UserId $Package android.permission.DUMP
}
if ($Mode -eq "auto") {
    Invoke-RaccordTv shell appops set --user $UserId $Package SYSTEM_ALERT_WINDOW allow
    Write-Host "Ouvre Raccord et sélectionne Adapter automatiquement. Relancer au démarrage reste facultatif."
} else {
    Write-Host "Ouvre Raccord depuis le lanceur de la TV."
}
Write-Host "Tu peux couper le débogage USB ou réseau. Les accès restent accordés."
Write-Host "Pour les retirer, reconnecte la TV et exécute .\setup-tv.ps1 -Serial $Serial -Mode revoke"
