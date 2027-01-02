#!/usr/bin/env bash
# French strings use typographic apostrophes.
# shellcheck disable=SC1112
# Guided setup. Never choose a device on behalf of the user.
set -euo pipefail

usage() {
    cat <<'HELP'
Usage
  bash setup-tv.sh --guide             Guided installation, permissions or removal.
  bash setup-tv.sh SERIAL --install    Install Raccord only.
  bash setup-tv.sh SERIAL --observe    Install Raccord and grant DUMP.
  bash setup-tv.sh SERIAL --auto       Install Raccord and allow DUMP and display over apps.
  bash setup-tv.sh SERIAL --revoke     Stop tracking and revoke both ADB grants.
Use the exact ADB serial of a TV you have already authorized.
Only dev.cadence.companion is changed. Prepare copies in the TV app.
HELP
}
if [[ ${1:-} == --help || ${1:-} == -h ]]; then usage; exit 0; fi
umask 077
here=$(cd "$(dirname "$0")" && pwd)
port=${ANDROID_ADB_SERVER_PORT:-5037}
fr=0
case "${LC_ALL:-${LC_MESSAGES:-${LANG:-}}}" in fr*|FR*) fr=1 ;; esac
say() { if ((fr)); then printf '%s\n' "$2"; else printf '%s\n' "$1"; fi; }
cancel() { say 'Cancelled. Remember to turn off debugging on the TV.' 'Annulé. Pense à désactiver le débogage sur la TV.'; exit 0; }
fail() { say "$1" "$2" >&2; exit 1; }
ask() {
    say "$1" "$2"
    printf '> '
    IFS= read -r reply || cancel
    [[ -n $reply ]] || cancel
}
confirm() {
    ask 'Type 1 to confirm. Press Enter to cancel.' 'Tape 1 pour confirmer. Entrée pour annuler.'
    [[ $reply == 1 ]] || cancel
}
digest() {
    local value
    if command -v sha256sum >/dev/null; then value=$(sha256sum < "$1")
    else value=$(shasum -a 256 < "$1"); fi
    printf '%s' "${value%% *}"
}
adb_bin="$here/platform-tools/adb"
if [[ ! -x $adb_bin ]]; then adb_bin=$(type -P adb || true); fi
bridge() { "$adb_bin" -P "$port" "$@"; }

# A disposable copy from Google. No sudo, permanent PATH change or redistribution of the SDK.
get_tools() {
    if [[ -n $adb_bin ]]; then return; fi
    local system hash url
    case "$(uname -s)-$(uname -m)" in
        Linux-x86_64)
            system=linux
            hash=214548146cadb2ca3508143d8a1d4be4c59de5bb837253e3ede89ed74cf450d1 ;;
        Darwin-arm64|Darwin-x86_64)
            system=darwin
            hash=df21339b9371fef9b19264404338dc686f59a88a1dce634b963da344909001d6 ;;
        *) fail 'Install adb with your system package manager, then start again.' \
                'Installe adb avec le gestionnaire de logiciels de ton système et relance cet assistant.' ;;
    esac
    command -v curl >/dev/null && command -v unzip >/dev/null ||
        fail 'Install curl and unzip, then run the guide again.' 'Installe curl et unzip, puis relance le guide.'
    url="https://dl.google.com/android/repository/platform-tools_r37.0.3-$system.zip"
    say 'ADB is the Google tool that connects this computer to your TV.' \
        'ADB est l’outil de Google qui relie cet ordinateur à ta TV.'
    say 'Review the Android SDK terms before downloading Platform-Tools for this session.' \
        'Lis les conditions du SDK Android avant de télécharger Platform-Tools pour cette session.'
    printf '%s\n' 'https://developer.android.com/studio/terms' "$url"
    say 'Do you accept the terms and want to download the tool?' \
        'Acceptes-tu les conditions et le téléchargement de l’outil ?'
    confirm
    temporary=$(mktemp -d "${TMPDIR:-/tmp}/raccord-tools.XXXXXXXX")
    trap 'rm -r -- "$temporary"' EXIT
    say 'Downloading and checking the Google archive…' 'Téléchargement et vérification de l’archive de Google…'
    curl -q --fail --silent --show-error --location --retry 2 --proto '=https' --proto-redir '=https' \
        --output "$temporary/google.zip" "$url" ||
        fail 'Download failed. Check your connection and start again.' 'Téléchargement impossible. Vérifie ta connexion et recommence.'
    [[ $(digest "$temporary/google.zip") == "$hash" ]] ||
        fail 'The Google archive failed verification. Stopped.' 'L’archive de Google ne correspond pas au fichier attendu. Arrêt.'
    unzip -q "$temporary/google.zip" -d "$temporary"
    adb_bin="$temporary/platform-tools/adb"
    [[ -x $adb_bin ]] || fail 'Could not extract adb.' 'Impossible d’extraire adb.'
}

# The code belongs in adb's own prompt, never in the command line or the guide.
endpoint() {
    local pattern='^([0-9]{1,3}\.){3}[0-9]{1,3}:[0-9]{1,5}$'
    local host n octet
    while true; do
        ask "$1" "$2"
        if [[ $3 == legacy && $reply != *:* ]]; then reply="$reply:5555"; fi
        if [[ $reply =~ $pattern ]]; then
            host=${reply%:*}
            n=${reply##*:}
            if ((10#$n > 0 && 10#$n <= 65535)); then
                local valid=1
                for octet in ${host//./ }; do
                    if [[ $octet == 0?* ]] || ((10#$octet > 255)); then valid=0; fi
                done
                if ((valid)); then return; fi
            fi
        fi
        say 'Use the four numbers on your TV, a colon and the port. Example only  192.0.2.8:39841' \
            'Recopie les quatre nombres, les deux-points et le port affichés. Exemple fictif  192.0.2.8:39841'
    done
}

connect_tv() {
    local route pairing
    address=''
    say '2/4   On the TV, open ⚙ Settings, then System or Device Preferences, then About.' \
        '2/4   Sur la TV, ouvre ⚙ Paramètres, puis Système ou Préférences relatives à l’appareil, puis À propos.'
    say 'Highlight Android TV OS build (or Build). Press OK seven times. Stop at “You are now a developer”.' \
        'Sur Build ou Build de l’OS Android TV, appuie 7 fois sur OK. Attends « Vous êtes désormais développeur ».'
    say 'Go back one level. Open Developer options. Which connection do you see?' \
        'Appuie une fois sur Retour et ouvre Options pour les développeurs. Quel choix vois-tu ?'
    say '1   Network debugging (SHIELD, address only)    2   Wireless debugging (pairing code)' \
        '1   Débogage réseau (SHIELD, adresse seule)    2   Débogage sans fil (code d’association)'
    say '3   USB data cable    4   Already connected' '3   Câble USB de données    4   Déjà connecté'
    ask 'Type 1, 2, 3 or 4. Press Enter to cancel.' 'Tape 1, 2, 3 ou 4. Entrée pour annuler.'
    route=$reply
    case "$route" in
        1|2) say 'Use your own trusted home network for the TV and computer. Avoid guest Wi-Fi.' \
                 'Relie les deux appareils au même réseau de confiance, chez toi. Évite le Wi-Fi invité.' ;;
        3) say 'Enable USB debugging. Connect a data cable to the TV device port only if the manufacturer supports it.' \
               'Active le débogage USB. Utilise le port et le câble de données indiqués par le fabricant pour relier un PC.' ;;
        4) ;;
        *) fail 'Choose a number from 1 to 4.' 'Choisis un nombre de 1 à 4.' ;;
    esac
    if [[ $route == 1 ]]; then
        say 'Enable Network debugging. Look below that switch. If it only shows an IP, port 5555 will be used.' \
            'Active Débogage réseau. Regarde sous l’interrupteur. Si tu vois seulement une adresse IP, le port 5555 sera utilisé.'
        endpoint 'Type the TV address (with the port if shown).' 'Recopie l’adresse de ta TV (avec le port si affiché).' legacy
        address=$reply
    elif [[ $route == 2 ]]; then
        say 'Enable Wireless debugging. Open it. Select Pair device with pairing code. Leave that box open.' \
            'Active puis ouvre Débogage sans fil. Choisis Associer avec un code. Laisse la fenêtre ouverte.'
        endpoint 'Type IP:port from the box with the six digits.' 'Recopie l’adresse IP:port de la fenêtre avec les six chiffres.' port
        pairing=$reply
        say 'When you see “Enter pairing code”, type the six digits and press Enter.' \
            'À « Enter pairing code », tape les six chiffres affichés sur la TV et valide avec Entrée.'
        bridge pair "$pairing" ||
            fail 'Pairing failed. Open a new code and restart the guide.' 'Échec de l’association. Demande un nouveau code et relance le guide.'
        say 'Close the code box. Stay in Wireless debugging. Find IP address & port on the main screen.' \
            'Ferme la fenêtre du code. Reste sur Débogage sans fil. Cherche Adresse IP et port sur cet écran.'
        while true; do
            endpoint 'Type the connection IP:port from that screen.' 'Recopie l’adresse IP:port de cet écran.' port
            if [[ ${pairing%:*} == "${reply%:*}" && $reply != "$pairing" ]]; then break; fi
            say 'Use the same TV, with its connection port. The pairing port was only for the code.' \
                'Garde la même TV et utilise le port de connexion. Celui du code a déjà servi.'
        done
        address=$reply
    fi
    say '3/4   Look at the TV. Allow debugging only for the computer you are using now.' \
        '3/4   Regarde la TV. Autorise le débogage uniquement pour cet ordinateur si tu viens de le demander.'
    if [[ -n $address ]]; then bridge connect "$address" || true; fi
}

select_tv() {
    local rows id state more label count choice
    local -a ids
    while true; do
        rows=$(bridge devices -l | tr -d '\r')
        count=0
        while read -r id state more; do
            [[ -n $id && $id != List && $id != -* ]] || continue
            if [[ -n $address && $id != "$address" ]]; then continue; fi
            label=''
            if [[ $more =~ model:([[:alnum:]_.-]+) ]]; then label=${BASH_REMATCH[1]//_/ }; fi
            case "$state" in
                device) count=$((count+1)); ids[$count]=$id
                        printf '  %d   %s   %s\n' "$count" "$label" "$id" ;;
                unauthorized) say "  $id · Accept the prompt on the TV." "  $id · Valide la demande sur la TV." ;;
                offline) say "  $id · Offline. Wake the TV and check the connection." "  $id · Hors ligne. Réveille la TV et vérifie la connexion." ;;
                no) say 'USB access denied. Check your computer’s USB device permissions.' \
                        'Accès USB refusé. Vérifie les droits USB de cet ordinateur.' ;;
            esac
        done <<< "$rows"
        if ((count==0)); then
            say 'No TV ready. Check the address, cable or authorization prompt. Restart the guide to change the address.' \
                'Aucune TV prête. Vérifie l’adresse, le câble ou la demande d’autorisation. Relance le guide pour changer d’adresse.'
        fi
        ask 'Type the number for your TV, R to refresh, or press Enter to cancel.' \
            'Tape le numéro de ta TV ou R pour actualiser. Entrée pour annuler.'
        choice=$reply
        if [[ $choice == r || $choice == R ]]; then
            if [[ -n $address ]]; then bridge connect "$address" || true; fi
        elif [[ $choice =~ ^[1-9][0-9]{0,3}$ ]] && ((choice<=count)); then
            serial=${ids[$choice]}
            return
        else
            say 'Pick a number from this list.' 'Choisis un numéro de cette liste.'
        fi
    done
}

guided=0
if [[ ${1:-} == --guide && $# == 1 ]]; then
    guided=1
    printf '\nRaccord   ·   Android TV\n'
    say 'Press Enter for English, or type F for French.' 'Entrée pour le français, ou E pour English.'
    printf '> '
    IFS= read -r reply || cancel
    case "$reply" in F|f) fr=1 ;; E|e) fr=0 ;; '') ;; *) fail 'Use F or E.' 'Tape F ou E.' ;; esac
    say '1/4   Choose what to do. Each number is followed by Enter.' '1/4   Que veux-tu faire ? Valide chaque numéro avec Entrée.'
    say '1   Install and match automatically (recommended)' '1   Installer et adapter automatiquement (recommandé)'
    say '2   Install and measure only' '2   Installer et mesurer seulement'
    say '3   Install Raccord only, for local copies' '3   Installer Raccord seul, pour les copies locales'
    say '4   Stop Raccord and remove both permissions' '4   Arrêter Raccord et retirer ses deux autorisations'
    ask 'Type 1, 2, 3 or 4. Press Enter to cancel.' 'Tape 1, 2, 3 ou 4. Entrée pour annuler.'
    case "$reply" in
        1) action=--auto ;;
        2) action=--observe ;;
        3) action=--install ;;
        4) action=--revoke ;;
        *) fail 'Choose a number from 1 to 4.' 'Choisis un nombre de 1 à 4.' ;;
    esac
else
    if [[ $# != 2 || -z $1 || $1 == -* || $1 == SERIAL || $1 =~ [[:space:]] ]]; then usage >&2; exit 2; fi
    serial=$1
    action=$2
    case "$action" in
        --install|--test|--observe|--auto|--revoke) ;;
        *) usage >&2; exit 2 ;;
    esac
fi
pkg=dev.cadence.companion
file=raccord.apk
apk="$here/$file"
if [[ ! -f $apk && -f $here/../companion/build/$file ]]; then
    apk="$here/../companion/build/$file"
fi
if [[ $action != --revoke ]]; then
    [[ -s "$apk" ]] || { echo "$file is missing." >&2; exit 1; }
    if [[ -f $here/SHA256SUMS ]]; then
        expected=$(awk -v file="$file" '$2==file{print $1}' "$here/SHA256SUMS")
        [[ ${#expected} == 64 ]] || { echo "Missing APK checksum." >&2; exit 1; }
        [[ $(digest "$apk") == "$expected" ]] || fail 'APK checksum mismatch. Download Raccord again.' \
            'Fichier APK incorrect. Télécharge Raccord de nouveau.'
    fi
fi
if ((guided)); then
    get_tools
    connect_tv
    select_tv
    printf '\n4/4   %s\n' "$serial"
    if [[ $action == --revoke ]]; then
        say 'Stop Raccord and remove both permissions on this TV?' \
            'Arrêter Raccord et retirer ses deux autorisations sur cette TV ?'
    else
        say 'Install or update Raccord for the current TV user? No streaming app will change.' \
            'Installer ou mettre à jour Raccord pour le profil actif ? Les lecteurs vidéo restent intacts.'
        if [[ $action == --observe || $action == --auto ]]; then
            say 'DUMP allows broad diagnostic access. Raccord reads video presentation times.' \
                'DUMP donne un accès étendu aux diagnostics Android. Raccord y lit les horaires d’affichage des images.'
        fi
        if [[ $action == --auto ]]; then
            say 'Display over apps lets a one-pixel window request a refresh rate.' \
                'Afficher par-dessus les applis permet à une fenêtre d’un pixel de demander la bonne fréquence.'
        fi
    fi
    confirm
fi
[[ -n $adb_bin ]] || fail 'Run bash setup-tv.sh --guide to download Google’s ADB tool.' \
    'Lance bash setup-tv.sh --guide pour télécharger l’outil ADB de Google.'
tv_device() { bridge -s "$serial" "$@"; }
[[ $(tv_device get-state | tr -d '\r') == device ]] ||
    fail 'TV missing or unauthorized. Accept the prompt on the TV and try again.' \
        'TV absente ou non autorisée. Valide la demande sur la TV et recommence.'
[[ $(tv_device get-serialno | tr -d '\r') == "$serial" ]] ||
    fail 'The TV identifier changed. Restart the guide.' 'La TV sélectionnée a changé. Relance le guide.'
user=$(tv_device shell am get-current-user | tr -d '\r')
[[ $user =~ ^[0-9]+$ ]] || fail 'Unknown Android user.' 'Profil Android introuvable.'
finish_setup() {
    say 'Turn off debugging in Developer options. The changes stay in place.' \
        'Désactive le débogage dans Options pour les développeurs. Les réglages restent en place.'
    if [[ $action != --revoke ]]; then
        say 'To remove both permissions later, run the guide again and choose 4.' \
            'Pour retirer les deux autorisations plus tard, relance l’assistant et choisis 4.'
    fi
}
if [[ $action == --revoke ]]; then
    report=$(tv_device shell dumpsys package "$pkg" | tr -d '\r')
    grep -Fq "Package [$pkg]" <<< "$report" ||
        fail 'Raccord was not found. No permissions changed.' 'Raccord est introuvable. Aucun changement.'
    if grep -Eq '^[[:space:]]*android\.permission\.DUMP(:|[[:space:]]|$)' <<< "$report"; then
        tv_device shell am force-stop --user "$user" "$pkg"
        tv_device shell appops set --user "$user" "$pkg" SYSTEM_ALERT_WINDOW deny
        tv_device shell pm revoke --user "$user" "$pkg" android.permission.DUMP
        say 'Stopped Raccord and revoked both permissions.' 'Raccord arrêté et autorisations retirées.'
    else
        tv_device shell appops set --user "$user" "$pkg" SYSTEM_ALERT_WINDOW deny
        say 'Removed the overlay grant. Disable fixed profiles in the legacy app.' \
            'Superposition désactivée. Désactive les profils fixes dans l’ancienne application.'
    fi
    finish_setup
    exit 0
fi
sdk=$(tv_device shell getprop ro.build.version.sdk | tr -d '\r')
[[ $sdk =~ ^[0-9]+$ && $sdk -ge 26 ]] ||
    fail 'Android 8 or later is required.' 'Android 8 ou plus récent est nécessaire.'
features=$(tv_device shell pm list features | tr -d '\r')
grep -Eq '^feature:android\.(software\.leanback|hardware\.type\.television)$' <<< "$features" ||
    fail 'Android TV support missing. Check which device you chose.' 'Android TV non détecté. Vérifie ton choix d’appareil.'
say 'Installing Raccord… Check the TV for a confirmation prompt.' \
    'Installation de Raccord… Regarde si la TV demande une confirmation.'
result=$(tv_device install --user "$user" -r "$apk") || {
    printf '%s\n' "$result" >&2
    fail 'Install failed. Check free space and any message on the TV.' \
        'Échec de l’installation. Vérifie l’espace libre et les messages sur la TV.'
}
printf '%s\n' "$result"
grep -Eq '^Success[[:space:]]*$' <<< "$result" ||
    fail 'Install incomplete. No permissions granted.' 'Installation incomplète. Aucune autorisation accordée.'
if [[ $action == --observe || $action == --auto ]]; then
    tv_device shell pm grant --user "$user" "$pkg" android.permission.DUMP ||
        fail 'The TV refused diagnostics. Local copies are still available.' \
            'La TV a refusé les diagnostics. Les copies locales restent disponibles.'
fi
if [[ $action == --auto ]]; then
    tv_device shell appops set --user "$user" "$pkg" SYSTEM_ALERT_WINDOW allow ||
        fail 'Open Raccord on the TV and allow Display over apps in the guide.' \
            'Ouvre Raccord sur la TV et autorise la superposition avec le guide.'
    say 'Open Raccord on the TV and choose Match frame rate. Then play a video.' \
        'Ouvre Raccord sur la TV et choisis Adapter automatiquement. Lance ensuite une vidéo.'
elif [[ $action == --observe ]]; then
    say 'Open Raccord on the TV and choose Observe without switching.' \
        'Ouvre Raccord sur la TV et choisis Observer sans changer l’écran.'
else
    say 'Open Raccord on the TV, choose Prime Video or Disney+, then Create copy.' 'Ouvre Raccord sur la TV, choisis Prime Video ou Disney+, puis Créer la copie.'
fi
finish_setup
