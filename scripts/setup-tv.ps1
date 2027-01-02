# Windows PowerShell 5.1 and PowerShell 7. All changes to the computer are local to the session.
[CmdletBinding()]
param(
    [string] $Serial,
    [ValidateSet("guide", "auto", "install", "observe", "revoke")]
    [string] $Mode = "guide"
)
$SetupFolder = $PSScriptRoot
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version 2
$Port = if ($env:ANDROID_ADB_SERVER_PORT) { [int]$env:ANDROID_ADB_SERVER_PORT } else { 5037 }
$Package = 'dev.cadence.companion'
$Fr = (Get-UICulture).TwoLetterISOLanguageName -eq 'fr'
$Guided = $Mode -eq 'guide'
$Temporary = $null
$Adb = Join-Path $SetupFolder 'platform-tools/adb.exe'
if (-not (Test-Path -LiteralPath $Adb -PathType Leaf)) {
    $Command = Get-Command adb -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
    $Adb = if ($Command) { $Command.Source } else { $null }
}

function Get-RaccordText([string] $English, [string] $French) {
    if ($Fr) { return $French }
    return $English
}
function Show-RaccordText([string] $English, [string] $French) {
    Write-Host (Get-RaccordText $English $French)
}
function Stop-RaccordGuide {
    Show-RaccordText 'Cancelled. Remember to turn off debugging on the TV.' "Annulé. Pense à désactiver le débogage sur la TV."
    throw [System.OperationCanceledException]::new()
}
function Read-RaccordChoice([string] $English, [string] $French) {
    $Reply = Read-Host (Get-RaccordText $English $French)
    if (-not $Reply) { Stop-RaccordGuide }
    return $Reply
}
function Confirm-RaccordStep {
    $Answer = Read-RaccordChoice 'Type 1 to confirm. Press Enter to cancel' 'Tape 1 pour confirmer. Entrée pour annuler'
    if ($Answer -ne '1') { Stop-RaccordGuide }
}
function Invoke-RaccordAdb {
    & $Adb -P $Port @args
    if ($LASTEXITCODE -ne 0) {
        throw (Get-RaccordText 'ADB failed. Check the TV connection and authorization.' "Échec de la commande ADB. Vérifie la connexion et les autorisations sur la TV.")
    }
}
function Invoke-RaccordTv { Invoke-RaccordAdb -s $Serial @args }

function Get-RaccordTools([string] $Folder) {
    $Uri = 'https://dl.google.com/android/repository/platform-tools_r37.0.3-win.zip'
    $Expected = '89d108360a3bf2924d3bea837239edaccc22fd6ff5befd3787c4348a9fe4f09d'
    Show-RaccordText 'ADB is the Google tool that connects this computer to your TV.' "ADB est l’outil de Google qui relie cet ordinateur à ta TV."
    Show-RaccordText 'Review the Android SDK terms before downloading Platform-Tools for this session.' 'Lis les conditions du SDK Android avant de télécharger Platform-Tools pour cette session.'
    Write-Host 'https://developer.android.com/studio/terms'
    Write-Host $Uri
    Show-RaccordText 'Do you accept the terms and want to download the tool?' "Acceptes-tu les conditions et le téléchargement de l’outil ?"
    Confirm-RaccordStep
    Show-RaccordText 'Downloading and checking the Google archive...' "Téléchargement et vérification de l’archive de Google…"
    $Archive = Join-Path $Folder 'google.zip'
    $Tls = [Net.ServicePointManager]::SecurityProtocol
    try {
        [Net.ServicePointManager]::SecurityProtocol = $Tls -bor [Net.SecurityProtocolType]::Tls12
        Invoke-WebRequest -UseBasicParsing -Uri $Uri -OutFile $Archive
    } finally {
        [Net.ServicePointManager]::SecurityProtocol = $Tls
    }
    if ((Get-FileHash -LiteralPath $Archive -Algorithm SHA256).Hash -ne $Expected) {
        throw (Get-RaccordText 'The Google archive failed verification. Stopped.' "L’archive de Google ne correspond pas au fichier attendu. Arrêt.")
    }
    Expand-Archive -LiteralPath $Archive -DestinationPath $Folder
    $Program = Join-Path $Folder 'platform-tools/adb.exe'
    if (-not (Test-Path -LiteralPath $Program -PathType Leaf)) {
        throw (Get-RaccordText 'Could not extract adb.' "Impossible d’extraire adb.")
    }
    return $Program
}

function Read-RaccordEndpoint([string] $English, [string] $French, [switch] $Legacy) {
    while ($true) {
        $Endpoint = Read-RaccordChoice $English $French
        if ($Legacy -and $Endpoint -notmatch ':') { $Endpoint += ':5555' }
        if ($Endpoint -match '^((?:[0-9]{1,3}\.){3}[0-9]{1,3}):([0-9]{1,5})$') {
            $Number = [int]$Matches[2]
            $Invalid = @($Matches[1].Split('.') | Where-Object { [int]$_ -gt 255 -or $_ -match '^0[0-9]' })
            if (-not $Invalid.Count -and $Number -ge 1 -and $Number -le 65535) { return $Endpoint }
        }
        Show-RaccordText 'Use the four numbers on your TV, a colon and the port. Example only  192.0.2.8:39841' 'Recopie les quatre nombres, les deux-points et le port affichés. Exemple fictif  192.0.2.8:39841'
    }
}

function Connect-RaccordTv([ref] $Address) {
    Show-RaccordText '2/4   On the TV, open Settings, then System or Device Preferences, then About.' "2/4   Sur la TV, ouvre Paramètres, puis Système ou Préférences relatives à l’appareil, puis À propos."
    Show-RaccordText 'Highlight Android TV OS build (or Build). Press OK seven times until you see "You are now a developer".' "Sur Build ou Build de l’OS Android TV, appuie 7 fois sur OK. Attends « Vous êtes désormais développeur »."
    Show-RaccordText 'Go back one level. Open Developer options. Which connection do you see?' 'Appuie une fois sur Retour et ouvre Options pour les développeurs. Quel choix vois-tu ?'
    Show-RaccordText '1   Network debugging (SHIELD, address only)    2   Wireless debugging (pairing code)' "1   Débogage réseau (SHIELD, adresse seule)    2   Débogage sans fil (code d’association)"
    Show-RaccordText '3   USB data cable    4   Already connected' '3   Câble USB de données    4   Déjà connecté'
    $Route = Read-RaccordChoice 'Type 1, 2, 3 or 4. Press Enter to cancel' 'Tape 1, 2, 3 ou 4. Entrée pour annuler'
    if ($Route -notin @('1','2','3','4')) { throw (Get-RaccordText 'Choose a number from 1 to 4.' 'Choisis un nombre de 1 à 4.') }
    if ($Route -in @('1','2')) {
        Show-RaccordText 'Use your own trusted home network for the TV and computer. Avoid guest Wi-Fi.' 'Relie les deux appareils au même réseau de confiance, chez toi. Évite le Wi-Fi invité.'
    }
    $Target = ''
    if ($Route -eq '1') {
        Show-RaccordText 'Enable Network debugging. Look below that switch. If it only shows an IP, port 5555 will be used.' "Active Débogage réseau. Regarde sous l’interrupteur. Si tu vois seulement une adresse IP, le port 5555 sera utilisé."
        $Target = Read-RaccordEndpoint 'Type the TV address (with the port if shown)' "Recopie l’adresse de ta TV (avec le port si affiché)" -Legacy
    } elseif ($Route -eq '2') {
        Show-RaccordText 'Enable Wireless debugging. Open it. Select Pair device with pairing code. Leave that box open.' 'Active puis ouvre Débogage sans fil. Choisis Associer avec un code. Laisse la fenêtre ouverte.'
        $Pair = Read-RaccordEndpoint 'Type IP:port from the box with the six digits' "Recopie l’adresse IP:port de la fenêtre avec les six chiffres"
        Show-RaccordText 'When you see "Enter pairing code", type the six digits and press Enter.' 'À « Enter pairing code », tape les six chiffres affichés sur la TV et valide avec Entrée.'
        # Keep the pairing code in adb's own prompt, out of the command line.
        & $Adb -P $Port pair $Pair
        if ($LASTEXITCODE -ne 0) { throw (Get-RaccordText 'Pairing failed. Open a new code and restart the guide.' "Échec de l’association. Demande un nouveau code et relance le guide.") }
        Show-RaccordText 'Close the code box. Stay in Wireless debugging. Find IP address & port on the main screen.' 'Ferme la fenêtre du code. Reste sur Débogage sans fil. Cherche Adresse IP et port sur cet écran.'
        while ($true) {
            $Target = Read-RaccordEndpoint 'Type the connection IP:port from that screen' "Recopie l’adresse IP:port de cet écran"
            if ($Pair.Split(':')[0] -eq $Target.Split(':')[0] -and $Target -ne $Pair) { break }
            Show-RaccordText 'Use the same TV, with its connection port. The pairing port was only for the code.' 'Garde la même TV et utilise le port de connexion. Celui du code a déjà servi.'
        }
    } elseif ($Route -eq '3') {
        Show-RaccordText 'Enable USB debugging. Connect a data cable to the TV device port only if the manufacturer supports it.' 'Active le débogage USB. Utilise le port et le câble de données indiqués par le fabricant pour relier un PC.'
    }
    Show-RaccordText '3/4   Look at the TV. Allow debugging only for the computer you are using now.' '3/4   Regarde la TV. Autorise le débogage uniquement pour cet ordinateur si tu viens de le demander.'
    $Address.Value = $Target
}

function Select-RaccordTv([string] $Target) {
    while ($true) {
        if ($Target) { & $Adb -P $Port connect $Target | Out-Host }
        $Rows = Invoke-RaccordAdb devices -l
        $Ids = @()
        foreach ($Row in $Rows) {
            if ($Row -notmatch '^(\S+)\s+(device|unauthorized|offline|no)\b(.*)$') { continue }
            $Id = $Matches[1]
            $State = $Matches[2]
            $Info = $Matches[3]
            if ($Target -and $Id -cne $Target) { continue }
            $Label = if ($Info -match 'model:([\w.-]+)') { $Matches[1].Replace('_',' ') } else { '' }
            switch ($State) {
                'device' { $Ids += $Id; Write-Host "  $($Ids.Count)   $Label   $Id" }
                'unauthorized' { Show-RaccordText "  $Id · Accept the prompt on the TV." "  $Id · Valide la demande sur la TV." }
                'offline' { Show-RaccordText "  $Id · Offline. Wake the TV and check the connection." "  $Id · Hors ligne. Réveille la TV et vérifie la connexion." }
                'no' { Show-RaccordText 'USB access denied. Check USB permissions.' 'Accès USB refusé. Vérifie les droits USB.' }
            }
        }
        if (-not $Ids.Count) {
            Show-RaccordText 'No TV ready. Check the address, cable or authorization prompt. Restart the guide to change the address.' "Aucune TV prête. Vérifie l’adresse, le câble ou la demande d’autorisation. Relance le guide pour changer d’adresse."
        }
        $Choice = Read-RaccordChoice 'Type the number for your TV, R to refresh, or press Enter to cancel' 'Tape le numéro de ta TV ou R pour actualiser. Entrée pour annuler'
        if ($Choice -eq 'r') { continue }
        if ($Choice -match '^[1-9][0-9]{0,3}$' -and [int]$Choice -le $Ids.Count) { return $Ids[[int]$Choice-1] }
        Show-RaccordText 'Pick a number from this list.' 'Choisis un numéro de cette liste.'
    }
}

try {
    if ($Guided) {
        Write-Host 'Raccord   ·   Android TV'
        $Language = Read-Host (Get-RaccordText 'Press Enter for English, or type F for French' 'Entrée pour le français, ou E pour English')
        if ($Language -eq 'F') { $Fr = $true }
        elseif ($Language -eq 'E') { $Fr = $false }
        elseif ($Language) { throw 'F / E' }
        Show-RaccordText '1/4   Choose what to do. Each number is followed by Enter.' '1/4   Que veux-tu faire ? Valide chaque numéro avec Entrée.'
        Show-RaccordText '1   Install and match automatically (recommended)' '1   Installer et adapter automatiquement (recommandé)'
        Show-RaccordText '2   Install and measure only' '2   Installer et mesurer seulement'
        Show-RaccordText '3   Install Raccord only, for local copies' '3   Installer Raccord seul, pour les copies locales'
        Show-RaccordText '4   Stop Raccord and remove both permissions' '4   Arrêter Raccord et retirer ses deux autorisations'
        $Choice = Read-RaccordChoice 'Type 1, 2, 3 or 4. Press Enter to cancel' 'Tape 1, 2, 3 ou 4. Entrée pour annuler'
        if ($Choice -notmatch '^[1-4]$') { throw (Get-RaccordText 'Choose a number from 1 to 4.' 'Choisis un nombre de 1 à 4.') }
        $Mode = @('auto','observe','install','revoke')[[int]$Choice-1]
    }
    if ($Mode -ne 'revoke') {
        $File = Join-Path $SetupFolder 'raccord.apk'
        if (-not (Test-Path -LiteralPath $File -PathType Leaf)) { $File = Join-Path $SetupFolder '../companion/build/raccord.apk' }
        if (-not (Test-Path -LiteralPath $File -PathType Leaf)) { throw (Get-RaccordText 'raccord.apk is missing.' 'Fichier raccord.apk introuvable.') }
        $Sums = Join-Path $SetupFolder 'SHA256SUMS'
        if (Test-Path -LiteralPath $Sums -PathType Leaf) {
            $Line = @(Get-Content -LiteralPath $Sums | Where-Object { $_ -match '^[a-f0-9]{64}  raccord\.apk$' })
            if ($Line.Count -ne 1 -or $Line[0].Substring(0, 64) -ne (Get-FileHash -LiteralPath $File -Algorithm SHA256).Hash) {
                throw (Get-RaccordText 'The APK checksum is missing or incorrect.' 'Fichier APK incorrect. Télécharge Raccord de nouveau.')
            }
        }
    }
    if ($Guided) {
        if (-not $Adb) {
            $Temporary = Join-Path ([IO.Path]::GetTempPath()) ('raccord-tools-' + [guid]::NewGuid().ToString('N'))
            New-Item -ItemType Directory -Path $Temporary | Out-Null
            $Adb = Get-RaccordTools $Temporary
        }
        $Address = ''
        Connect-RaccordTv ([ref]$Address)
        $Serial = Select-RaccordTv $Address
        Write-Host "4/4   $Serial"
        if ($Mode -eq 'revoke') {
            Show-RaccordText 'Stop Raccord and remove both permissions on this TV?' 'Arrêter Raccord et retirer ses deux autorisations sur cette TV ?'
        } else {
            Show-RaccordText 'Install or update Raccord for the current TV user? No streaming app will change.' 'Installer ou mettre à jour Raccord pour le profil actif ? Les lecteurs vidéo restent intacts.'
            if ($Mode -in @('auto','observe')) {
                Show-RaccordText 'DUMP allows broad diagnostic access. Raccord reads video presentation times.' "DUMP donne un accès étendu aux diagnostics Android. Raccord y lit les horaires d’affichage des images."
            }
            if ($Mode -eq 'auto') {
                Show-RaccordText 'Display over apps lets a one-pixel window request a refresh rate.' "Afficher par-dessus les applis permet à une fenêtre d’un pixel de demander la bonne fréquence."
            }
        }
        Confirm-RaccordStep
    }
    if (-not $Adb) { throw (Get-RaccordText 'Run the guide to get the ADB tool from Google.' "Relance l’assistant pour obtenir ADB.") }
    if (-not $Serial -or $Serial -eq 'SERIAL' -or $Serial -match '^-|\s') { throw 'Pass the exact TV identifier with -Serial.' }
    if ((Invoke-RaccordTv get-state) -ne 'device') { throw (Get-RaccordText 'TV missing or unauthorized.' 'TV absente ou non autorisée.') }
    if ((Invoke-RaccordTv get-serialno) -cne $Serial) { throw (Get-RaccordText 'Unexpected ADB serial.' 'La TV sélectionnée a changé. Relance le guide.') }
    $UserId = Invoke-RaccordTv shell am get-current-user
    if ($UserId -notmatch '^\d+$') { throw (Get-RaccordText 'Unknown Android user.' 'Profil Android introuvable.') }
    if ($Mode -eq 'revoke') {
        $Report = (Invoke-RaccordTv shell dumpsys package $Package) -join [Environment]::NewLine
        if (-not $Report.Contains("Package [$Package]")) { throw (Get-RaccordText 'Raccord was not found. No permissions changed.' 'Raccord est introuvable. Aucun changement.') }
        if ($Report -match '(?m)^\s*android\.permission\.DUMP(:|\s|$)') {
            Invoke-RaccordTv shell am force-stop --user $UserId $Package
            Invoke-RaccordTv shell appops set --user $UserId $Package SYSTEM_ALERT_WINDOW deny
            Invoke-RaccordTv shell pm revoke --user $UserId $Package android.permission.DUMP
        } else {
            Invoke-RaccordTv shell appops set --user $UserId $Package SYSTEM_ALERT_WINDOW deny
        }
        Show-RaccordText 'Removed ADB grants.' 'Autorisations retirées.'
    } else {
        $Sdk = Invoke-RaccordTv shell getprop ro.build.version.sdk
        if ($Sdk -notmatch '^\d+$' -or [int]$Sdk -lt 26) { throw (Get-RaccordText 'Android 8 or later is required.' 'Android 8 ou plus récent est nécessaire.') }
        $Features = Invoke-RaccordTv shell pm list features
        if (-not ($Features -match '^feature:android\.(software\.leanback|hardware\.type\.television)$')) {
            throw (Get-RaccordText 'Android TV support missing. Check which device you chose.' "Android TV non détecté. Vérifie ton choix d’appareil.")
        }
        Show-RaccordText 'Installing Raccord... Check the TV for a confirmation prompt.' 'Installation de Raccord… Regarde si la TV demande une confirmation.'
        $Result = Invoke-RaccordTv install --user $UserId -r $File
        Write-Output $Result
        if (-not ($Result -match '^Success\s*$')) { throw (Get-RaccordText 'Installation incomplete. No permissions were granted.' 'Installation incomplète. Aucune autorisation accordée.') }
        if ($Mode -in @('observe', 'auto')) {
            Invoke-RaccordTv shell pm grant --user $UserId $Package android.permission.DUMP
        }
        if ($Mode -eq 'auto') {
            Invoke-RaccordTv shell appops set --user $UserId $Package SYSTEM_ALERT_WINDOW allow
            Show-RaccordText 'Open Raccord on the TV and choose Match frame rate. Then play a video.' 'Ouvre Raccord sur la TV et choisis Adapter automatiquement. Lance ensuite une vidéo.'
        } elseif ($Mode -eq 'observe') {
            Show-RaccordText 'Open Raccord on the TV and choose Observe without switching.' "Ouvre Raccord sur la TV et choisis Observer sans changer l’écran."
        } else {
            Show-RaccordText 'Open Raccord on the TV, choose Prime Video or Disney+, then Create copy.' 'Ouvre Raccord sur la TV, choisis Prime Video ou Disney+, puis Créer la copie.'
        }
        Show-RaccordText 'To remove both permissions later, run the guide again and choose 4.' "Pour retirer les deux autorisations plus tard, relance l’assistant et choisis 4."
    }
    Show-RaccordText 'Turn off debugging in Developer options. The changes stay in place.' 'Désactive le débogage dans Options pour les développeurs. Les réglages restent en place.'
} catch [System.OperationCanceledException] {
    return
} finally {
    if ($Temporary -and (Test-Path -LiteralPath $Temporary)) {
        # The adb server can still be running from this folder on Windows. Do not kill another session.
        Remove-Item -LiteralPath $Temporary -Recurse -Force -ErrorAction SilentlyContinue
        if (Test-Path -LiteralPath $Temporary) {
            Show-RaccordText "Windows is using the temporary ADB files. After a restart you can remove $Temporary" "Windows utilise les fichiers temporaires. Après redémarrage, tu peux supprimer $Temporary"
        }
    }
}
