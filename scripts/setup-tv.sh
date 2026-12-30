#!/usr/bin/env bash
# Guided setup. Never choose a device on behalf of the user.
set -euo pipefail

usage() {
    cat <<'HELP'
Utilisation
  bash setup-tv.sh --guide             Guide pas à pas pour le mode automatique.
  bash setup-tv.sh SERIAL --install    Installe uniquement Raccord, sans accorder d’accès.
  bash setup-tv.sh SERIAL --observe    Installe Raccord et accorde DUMP.
  bash setup-tv.sh SERIAL --auto       Installe Raccord et accorde DUMP et la superposition.
  bash setup-tv.sh SERIAL --revoke     Arrête le suivi et retire les deux accès ADB.
Remplacer SERIAL par l’identifiant ADB complet de la TV déjà autorisée.
Le script ne modifie que dev.cadence.companion. Les copies se préparent dans l’application.
HELP
}
if [[ ${1:-} == --help || ${1:-} == -h ]]; then usage; exit 0; fi
here=$(cd "$(dirname "$0")" && pwd)
if [[ -x $here/platform-tools/adb ]]; then export PATH="$here/platform-tools:$PATH"; fi
if [[ ${1:-} == --guide && $# == 1 ]]; then
    command -v adb >/dev/null || {
        echo "Télécharge Android SDK Platform-Tools sur https://developer.android.com/tools/releases/platform-tools"
        echo "Place le dossier platform-tools près de ce script, puis relance le guide."
        exit 1
    }
    echo "1/4  Sur ta TV, ouvre Paramètres, Système, À propos. Appuie 7 fois sur Build."
    echo "     Dans Options pour les développeurs, active le débogage USB ou réseau sur un réseau de confiance."
    echo "2/4  Branche le câble de données ou indique l’adresse exacte montrée par ta TV."
    read -r -p "Adresse IP:port d’association, ou Entrée si aucun code n’est proposé > " pair
    if [[ -n $pair ]]; then
        [[ $pair =~ ^[a-zA-Z0-9._-]+:[0-9]{1,5}$ && $pair != -* ]] || { echo "Adresse invalide."; exit 2; }
        adb -P "${ANDROID_ADB_SERVER_PORT:-5037}" pair "$pair"
    fi
    read -r -p "Adresse IP:port de connexion, ou Entrée pour USB ou TV déjà connectée > " address
    if [[ -n $address ]]; then
        [[ $address =~ ^[a-zA-Z0-9._-]+:[0-9]{1,5}$ && $address != -* ]] || { echo "Adresse invalide."; exit 2; }
        adb -P "${ANDROID_ADB_SERVER_PORT:-5037}" connect "$address"
    fi
    echo "3/4  Accepte uniquement la demande de ton ordinateur sur la TV."
    adb -P "${ANDROID_ADB_SERVER_PORT:-5037}" devices
    echo "     Le mode automatique installe Raccord puis accorde DUMP (diagnostics étendus)"
    echo "     et SYSTEM_ALERT_WINDOW (superposition de 1 pixel). Aucun autre APK ne sera installé."
    read -r -p "Saisis l’identifiant complet de la TV marquée device, ou Entrée pour annuler > " chosen
    [[ -n $chosen ]] || { echo "Installation annulée."; exit 0; }
    echo "4/4  Vérification de la TV et installation de Raccord"
    set -- "$chosen" --auto
fi
if [[ $# != 2 || -z $1 || $1 == -* || $1 == SERIAL ]]; then usage >&2; exit 2; fi
serial=$1
action=$2
case "$action" in
    --install|--test|--observe|--auto|--revoke) ;;
    *) usage >&2; exit 2 ;;
esac
pkg=dev.cadence.companion
file=raccord.apk
apk="$here/$file"
if [[ ! -f $apk && -f $here/../companion/build/$file ]]; then
    apk="$here/../companion/build/$file"
fi
if [[ $action != --revoke ]]; then
    [[ -s "$apk" ]] || { echo "$file introuvable." >&2; exit 1; }
    if [[ -f $here/SHA256SUMS ]]; then
        expected=$(awk -v file="$file" '$2==file{print $1}' "$here/SHA256SUMS")
        [[ ${#expected} == 64 ]] || { echo "Empreinte de l’APK absente." >&2; exit 1; }
        if command -v sha256sum >/dev/null; then actual=$(sha256sum "$apk")
        else actual=$(shasum -a 256 "$apk"); fi
        [[ ${actual%% *} == "$expected" ]] || { echo "Empreinte de l’APK incorrecte." >&2; exit 1; }
    fi
fi
command -v adb >/dev/null || { echo "Installer Android SDK Platform-Tools et ajouter adb au PATH." >&2; exit 1; }
tv_device() { adb -P "${ANDROID_ADB_SERVER_PORT:-5037}" -s "$serial" "$@"; }
[[ $(tv_device get-state | tr -d '\r') == device ]] || { echo "TV absente ou non autorisée." >&2; exit 1; }
[[ $(tv_device get-serialno | tr -d '\r') == "$serial" ]] || { echo "Identifiant ADB inexact." >&2; exit 1; }
user=$(tv_device shell am get-current-user | tr -d '\r')
[[ $user =~ ^[0-9]+$ ]] || { echo "Profil Android inconnu." >&2; exit 1; }
if [[ $action == --revoke ]]; then
    # The profiles edition has no DUMP declaration. Android can reject a pm revoke in
    # that case, even if an old app-op remains from an earlier measurement install.
    report=$(tv_device shell dumpsys package "$pkg" | tr -d '\r')
    if ! grep -Fq "Package [$pkg]" <<< "$report"; then
        echo "Raccord introuvable. Aucun accès modifié." >&2
        exit 1
    fi
    if ! grep -Eq '^[[:space:]]*android\.permission\.DUMP(:|[[:space:]]|$)' <<< "$report"; then
        tv_device shell appops set --user "$user" "$pkg" SYSTEM_ALERT_WINDOW deny
        echo "L’édition installée ne demande pas DUMP. Superposition classique retirée."
        echo "Pour arrêter les profils, utilise Désactiver les profils dans l’ancienne édition."
        exit 0
    fi
    tv_device shell am force-stop --user "$user" "$pkg"
    tv_device shell appops set --user "$user" "$pkg" SYSTEM_ALERT_WINDOW deny
    tv_device shell pm revoke --user "$user" "$pkg" android.permission.DUMP
    echo "Suivi de Raccord arrêté et accès ADB retirés."
    exit 0
fi
sdk=$(tv_device shell getprop ro.build.version.sdk | tr -d '\r')
[[ $sdk =~ ^[0-9]+$ && $sdk -ge 26 ]] || { echo "Android 8 ou plus récent requis." >&2; exit 1; }
features=$(tv_device shell pm list features | tr -d '\r')
grep -Eq '^feature:android\.(software\.leanback|hardware\.type\.television)$' <<< "$features" ||
    { echo "Appareil non identifié comme Android TV." >&2; exit 1; }
result=$(tv_device install --user "$user" -r "$apk")
printf '%s\n' "$result"
grep -q 'Success' <<< "$result" || exit 1
if [[ $action == --observe || $action == --auto ]]; then
    tv_device shell pm grant --user "$user" "$pkg" android.permission.DUMP
fi
if [[ $action == --auto ]]; then
    tv_device shell appops set --user "$user" "$pkg" SYSTEM_ALERT_WINDOW allow
fi
if [[ $action == --auto ]]; then
    echo "Ouvre Raccord sur la TV et sélectionne Adapter automatiquement."
    echo "Pour conserver l’adaptation après redémarrage, active Relancer au démarrage."
else
    echo "Ouvre Raccord depuis le lanceur de la TV."
fi
echo "Tu peux couper le débogage USB ou réseau. Les accès restent accordés."
echo "Pour les retirer, reconnecte la TV et exécute bash setup-tv.sh $serial --revoke"
