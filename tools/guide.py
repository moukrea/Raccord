#!/usr/bin/env python3
"""Generate the English and French static guides. Both work from disk without a web server."""
from html import escape
from pathlib import Path
import shutil

ROOT = Path(__file__).resolve().parents[1]
DOCS = ROOT / "docs"
REPO = "https://github.com/moukrea/Raccord"
DOWNLOAD = REPO + "/releases/latest/download/"
SDK = "https://developer.android.com/tools/releases/platform-tools"
PIN = "https://www.primevideo.com/settings/parental-controls"

# A consistent 24-unit outline grid for the guide navigation.
ICONS = {
    "start": "M12 6C8 3 4 4 2 4v15c3-1 6-1 10 1 4-2 7-2 10-1V4c-3-1-7-1-10 2v14",
    "install": "M12 3v12m-5-5 5 5 5-5M4 16v4h16v-4",
    "demo": "M3 5h18v14H3ZM10 8l6 4-6 4Z",
    "match": "M3 12h4l3-8 4 16 3-8h4",
    "copies": "M9 8h12v13H9zM15 5V3H3v12h3",
    "prime": "M4 5h16M8 11h12M4 17h16M5 11H2m10-8v4m4 8v4",
    "updates": "M4 11a8 8 0 0 1 14-4l2 2m0-5v5h-5m5 4a8 8 0 0 1-14 4l-2-2m0 5v-5h5",
    "troubleshooting": "M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0M9 9a3 3 0 1 1 4 3c-1 .4-1 1-1 2m0 3h.01",
    "privacy": "M12 2 3 6v5c0 5 4 9 9 11 5-2 9-6 9-11V6ZM8 12l3 3 5-6",
    "menu": "M3 6h18M3 12h18M3 18h18",
    "search": "M17 10a7 7 0 1 1-14 0 7 7 0 1 1 14 0m-2 5 6 6",
    "right": "m9 6 6 6-6 6",
    "left": "m15 6-6 6 6 6",
    "close": "m6 6 12 12M6 18 18 6",
    "appearance": "M21 12a9 9 0 1 1-18 0 9 9 0 1 1 18 0M12 3v18a9 9 0 0 0 0-18",
    "link": "M9 5H4v15h15v-5M10 14 21 3m-8 0h8v8",
    "play": "M6 3v18l15-9z",
}


def icon(key):
    return ('<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" '
            'stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">'
            f'<path d="{ICONS[key]}"/></svg>')


def guide(language):
    def t(en, fr):
        return fr if language == "fr" else en

    def link(url, label):
        return f'<a href="{url}">{label}</a>'

    def paragraph(en, fr):
        return f"<p>{t(en, fr)}</p>"

    def note(en, fr):
        return f'<aside class="note">{t(en, fr)}</aside>'

    def h(en, fr):
        return f"<h2>{t(en, fr)}</h2>"

    def steps(*items):
        return '<ol>' + ''.join('<li>' + t(*item) + '</li>' for item in items) + '</ol>'

    def shot(name, en, fr):
        caption = t(en, fr)
        return (f'<figure><button class="zoom" aria-label="{t("Enlarge", "Agrandir")} · {caption}">'
                f'<img src="../screenshots/{name}-light-{language}.png" data-shot="{name}" '
                f'width="1280" height="720" alt="{caption}"></button><figcaption>{caption}</figcaption></figure>')

    def command(code):
        return (f'<div class="command"><pre><code>{escape(code)}</code></pre>'
                f'<button data-copy title="{t("Copy", "Copier")}">{icon("copies")}'
                f'<span>{t("Copy", "Copier")}</span></button></div>')

    def faq(question, answer):
        return f'<details><summary>{question}{icon("right")}</summary><p>{answer}</p></details>'

    first = t("Get started", "Pour commencer")
    daily = t("On the TV", "Sur la TV")
    help_group = t("Help", "Aide")
    chapters = []
    def add(key, group, title, heading, intro, *parts):
        chapters.append((key, group, t(*title), t(*heading), t(*intro), "".join(parts)))

    add("start", first, ("Start here", "Découvrir"),
        ("Why does a slow pan judder?", "Pourquoi un panoramique saccade-t-il ?"),
        ("A film at 24 frames per second can look uneven on a 60 Hz screen. Raccord follows the video and asks Android for a refresh rate that keeps each frame on screen for the same length of time.",
         "Un film à 24 images par seconde peut saccader sur un écran à 60 Hz. Raccord suit la vidéo et demande à Android une fréquence qui laisse chaque image à l’écran aussi longtemps que la précédente."),
        shot("home", "Raccord on Android TV. The test display offers only 60 Hz.", "Raccord sur Android TV. L’écran de test propose uniquement 60 Hz."),
        h("Which route suits you?", "Quel parcours choisir ?"),
        paragraph('For <b>Netflix, Prime Video and Disney+</b>, keep the official apps. '+link("#install", "Set up ADB once")+" on a computer. Then use your remote.",
                  'Pour <b>Netflix, Prime Video et Disney+</b>, garde les applications officielles. '+link("#install", "Configure ADB une fois")+" sur ordinateur. La télécommande suffit ensuite."),
        paragraph("For Prime Video and Disney+ you can also "+link("#copies","make a separate copy on the TV")+". This needs no ADB. A player may reject a copy. The optional Prime offer filter lives here.",
                  "Pour Prime Video et Disney+, tu peux aussi "+link("#copies","créer une copie sur la TV")+". Ce parcours fonctionne sans ADB. Le service peut refuser la copie. Le filtre Prime y est facultatif."),
        note("You need Android TV 8 or later. Switching requires a compatible mode at your current resolution. The TV, box and receiver all matter.",
             "Il faut Android TV 8 ou plus récent. La bascule demande une fréquence compatible à la résolution actuelle. La TV, le boîtier et l’ampli entrent tous en jeu."))

    setup = ('<div class="switches" data-os><button value="unix">macOS / Linux</button><button value="windows">Windows</button></div>')
    for os_name, online, disk in [
        ("unix", "curl -fsSL " + DOWNLOAD + "install.sh | sh", "bash setup-tv.sh --guide"),
        ("windows", "irm " + DOWNLOAD + "install.ps1 | iex", r".\setup-tv.ps1")
    ]:
        shell = t("a terminal", "un terminal") if os_name == "unix" else "PowerShell"
        setup += (f'<section data-platform="{os_name}"><h3>{t("Open ", "Ouvre ")}{shell}</h3>' +
                  paragraph("If <code>adb</code> is on your PATH, start the guided installer.", "Si <code>adb</code> est dans le PATH, lance l’assistant.") +
                  command(online) + paragraph("Already extracted the ZIP? Run this instead in the extracted folder.",
                                             "Tu as déjà décompressé le ZIP ? Utilise cette commande dans le dossier extrait.") +
                  command(disk) + '</section>')
    add("install", first, ("Install", "Installation"),
        ("Connect your TV once", "Connecter la TV une seule fois"),
        ("The assistant installs Raccord on the TV you select. It helps you pair, authorize access and check the connection.",
         "L’assistant installe Raccord sur la TV que tu sélectionnes. Il te guide pour l’association, les autorisations et la vérification de la connexion."),
        h("1. Prepare your TV", "1. Prépare ta TV"),
        paragraph("Open <b>Settings → System</b> or <b>Device preferences → About</b>. Select <b>Build</b> seven times. Under Developer options, turn on USB or wireless debugging. Use a private network you trust.",
                  "Ouvre <b>Paramètres → Système</b> ou <b>Préférences relatives à l’appareil → À propos</b>. Appuie sept fois sur <b>Build</b>. Dans les options pour les développeurs, active le débogage USB ou réseau sur un réseau de confiance."),
        h("2. On your computer", "2. Sur l’ordinateur"),
        paragraph("Extract Google's "+link(SDK, "Platform-Tools")+". Put <code>adb</code> on your PATH, or extract "+link(DOWNLOAD+"raccord.zip","raccord.zip")+" and place the <code>platform-tools</code> folder next to the setup scripts.",
                  "Décompresse les "+link(SDK,"Platform-Tools de Google")+". Ajoute <code>adb</code> au PATH, ou décompresse "+link(DOWNLOAD+"raccord.zip","raccord.zip")+" et mets le dossier <code>platform-tools</code> à côté des assistants."),
        setup,
        h("3. Follow the prompts", "3. Réponds à l’assistant"),
        steps(("For USB, use a data cable and leave both address prompts blank. For wireless debugging, enter the pairing IP and port only if the TV shows a code. Enter that code on the computer.",
               "En USB, utilise un câble de données et laisse les deux adresses vides. En réseau, indique l’adresse IP et le port d’association uniquement si la TV affiche un code. Saisis ce code sur l’ordinateur."),
              ("Enter the connection IP and port shown by the TV. This port can differ from the pairing port. Approve only the connection from your computer.",
               "Indique l’adresse IP et le port de connexion affichés par la TV. Ce port peut différer du port d’association. Accepte uniquement la demande de ton ordinateur."),
              ("Type the <b>full serial</b> of the TV marked <code>device</code>. A blank entry cancels installation. After setup, turn off debugging. The two permissions stay in place.",
               "Saisis <b>l’identifiant complet</b> de la TV marquée <code>device</code>. Une réponse vide annule l’installation. Une fois la procédure terminée, coupe le débogage. Les deux autorisations restent accordées.")),
        shot("setup", "ADB setup and permissions shows both grants on the TV.", "Le guide ADB affiche les deux autorisations sur la TV."),
        note("DUMP grants broad access to Android diagnostics. Display over apps lets a one-pixel window request a display mode. "+link("#privacy","Review and revoke access")+".",
             "DUMP donne un accès étendu aux diagnostics Android. Une superposition d’un pixel permet de demander un mode d’écran. "+link("#privacy","Consulter et retirer les accès")+"."))

    add("match", daily, ("Match frame rate", "Adapter la fréquence"),
        ("Check a title, then let Raccord follow it", "Mesurer un programme puis activer le suivi"),
        ("You never have to choose a fixed rate for an app. The next video can use a different mode.",
         "Tu n’as pas à choisir une fréquence fixe par application. La vidéo suivante peut utiliser un autre mode."),
        steps(("Open <b>Observe without switching</b>. Start a title in the official app and let it run for a minute, past the opening animation.",
               "Choisis <b>Observer sans changer l’écran</b>. Lance une vidéo dans l’application officielle et laisse-la tourner une minute, au-delà de l’animation d’ouverture."),
              ("Reopen Raccord and look for <b>Last reading</b>. Raccord keeps the last stable measurement for this session when a small preview starts. Distinguishing 23.976 from 24 can take time.",
               "Rouvre Raccord et consulte <b>Dernière mesure</b>. Raccord garde la dernière valeur stable de cette session même si un petit aperçu démarre. Distinguer 23,976 de 24 peut prendre du temps."),
              ("Choose <b>Match frame rate</b>. Play the title again. Check the TV or receiver's signal information during playback. A short black screen can accompany an HDMI change.",
               "Choisis <b>Adapter automatiquement</b>. Relance le programme. Vérifie le signal sur la TV ou l’ampli pendant la lecture. Un bref écran noir peut accompagner le changement HDMI."),
              ("Stop playback. Raccord releases its request. Android decides the resulting mode. Enable <b>Start at boot</b> to resume tracking after a restart.",
               "Arrête la lecture. Raccord retire sa demande. Android choisit le mode de retour. Active <b>Relancer au démarrage</b> pour reprendre le suivi après un redémarrage.")),
        h("What should the TV report?", "Que doit indiquer la TV ?"),
        paragraph("25 fps works at 50 Hz. 23.976 fps works at 23.976 or 119.88 Hz. If your display already matches, it stays as it is. "+link("#demo","Compare a few examples")+".",
                  "25 i/s convient à 50 Hz. 23,976 i/s convient à 23,976 ou 119,88 Hz. Un écran déjà compatible ne bascule pas. "+link("#demo","Comparer des exemples")+"."),
        note("Android may ignore the request. If the screen stays at 60 Hz, check the "+link("#troubleshooting","troubleshooting steps")+".",
             "Android peut ignorer la demande. Si l’écran reste à 60 Hz, consulte "+link("#troubleshooting","le dépannage")+"."))

    add("copies", daily, ("Patched copies", "Copies patchées"),
        ("Keep the original and a copy", "Garder l’original et une copie"),
        ("Prime Video and Disney+ can run as separate, locally signed copies. They request a refresh rate from their own window. Netflix uses the official app with the ADB setup.",
         "Prime Video et Disney+ peuvent avoir une copie signée localement. Chaque copie demande une fréquence depuis sa propre fenêtre. Netflix utilise l’original avec la configuration ADB."),
        shot("copies", "Raccord checks for the original Android TV versions before offering to build.", "Raccord vérifie la présence des versions Android TV officielles avant de proposer la création."),
        steps(("Install the official player from Google Play on the TV. If needed, transfer "+link(DOWNLOAD+"raccord.apk", "raccord.apk")+" to the TV and install it. ADB is optional for this route.",
               "Installe l’application officielle depuis Google Play sur la TV. Au besoin, transfère "+link(DOWNLOAD+"raccord.apk", "raccord.apk")+" sur la TV et installe-le. ADB est facultatif pour ce parcours."),
              ("Open <b>Patched copies</b> and choose the player. Select <b>Create copy → Prepare</b>. Raccord verifies the publisher and builds on the TV.",
               "Ouvre <b>Copies patchées</b> et sélectionne le lecteur. Choisis <b>Créer la copie → Préparer</b>. Raccord vérifie l’éditeur et prépare la copie sur la TV."),
              ("Allow Raccord to install apps if requested. Return, select <b>Install copy</b> and confirm in Android. The copy has separate storage. Sign-in or playback may fail.",
               "Si nécessaire, autorise Raccord à installer des applications. Reviens, sélectionne <b>Installer la copie</b> et confirme dans Android. Le stockage est séparé. La connexion ou la lecture peuvent échouer."),
              ("Look for the white Raccord mark under the service logo. A neutral tile with the player's name replaces unsupported banners. The copy has its own frame rate switch.",
               "Repère la signature blanche Raccord sous le logo du service. Une tuile neutre au nom du lecteur remplace les bannières incompatibles. La copie a son propre interrupteur d’adaptation.")),
        note("Keep Raccord's data. Removing it also removes the keys needed for "+link("#updates","copy updates")+".",
             "Conserve les données de Raccord. Les effacer supprime aussi les clés nécessaires aux "+link("#updates","mises à jour des copies")+"."))
    add("prime", daily, ("Prime Video", "Prime Video"),
        ("See fewer offers on Prime Video", "Limiter les offres sur Prime Video"),
        ("Use the Prime tab in the official app, or select a channel you subscribe to. In a managed copy, you can also hide recognized offer tiles.",
         "Dans l’application officielle, ouvre l’onglet Prime ou l’icône d’une chaîne à laquelle tu es abonné. Une copie gérée permet aussi de cacher les offres reconnues."),
        shot("prime", "The display filter and Amazon purchase restrictions are separate controls.", "Le filtre visuel et les restrictions d’achat Amazon sont deux réglages distincts."),
        h("Filter the copy", "Filtrer la copie"),
        paragraph("Open <b>Prime Video · Offers and purchases → Hide extra offers</b>. Follow the prompts to prepare a copy if needed. The filter looks for the yellow shopping bag in supported menus. You can leave frame rate matching off in the copy.",
                  "Choisis <b>Prime Video · Catalogue et achats → Masquer les suppléments</b>. Si nécessaire, suis les étapes pour créer une copie. Le filtre recherche les sacs jaunes dans les menus compatibles. L’adaptation de la cadence peut rester désactivée sur la copie."),
        note("It cannot read your subscription. It can miss paid offers and hide titles you own. Purchases, rentals and new subscriptions remain possible.",
             "Le filtre ignore tes abonnements. Il peut laisser passer des offres et cacher des titres inclus. Achats, locations et nouvelles souscriptions restent possibles."),
        h("Protect purchases", "Protéger les achats"),
        steps(("Choose <b>Set up the Amazon PIN</b> or visit "+link(PIN,"Amazon parental controls")+". Sign in as the account owner.",
               "Choisis <b>Configurer le code PIN Amazon</b> ou ouvre "+link(PIN,"le contrôle parental Amazon")+". Connecte-toi avec le compte du titulaire."),
              ("Set a private PIN and enable purchase restrictions. Check each device before sharing it. Raccord cannot see your PIN or confirm the setting.",
               "Définis un code privé et active les restrictions d’achat. Vérifie chaque appareil avant de le confier à quelqu’un. Raccord ne voit ni ton code ni l’état de cette protection.")))
    add("updates", daily, ("Updates", "Mises à jour"),
        ("Update Raccord or a player", "Mettre à jour Raccord ou un lecteur"),
        ("The button at the top of the home screen updates Raccord. Alerts under Patched copies tell you about the two player copies.",
         "Le bouton en haut de l’accueil concerne Raccord. Les alertes dans Copies patchées concernent les deux lecteurs."),
        shot("settings", "Settings and updates, with automatic checks turned off.", "Réglages et mises à jour, recherche automatique désactivée."),
        h("Raccord", "Raccord"),
        paragraph("Choose <b>Update</b> or <b>Settings and updates → Check now</b>. Read the changes, allow installation if prompted, then confirm in Android. Reopen Raccord. Checks run on launch with an hourly limit and about every six hours when Android allows it.",
                  "Sélectionne <b>Mettre à jour</b> ou <b>Réglages et mises à jour → Vérifier maintenant</b>. Lis les changements, autorise l’installation si besoin puis confirme dans Android. Rouvre Raccord. La vérification se fait au lancement, au plus une fois par heure, puis environ toutes les six heures si Android le permet."),
        paragraph("On older versions, install "+link(DOWNLOAD+"raccord.apk","the latest APK")+" over your current one or rerun the installer. Your preferences and local keys stay in place.",
                  "Avec une ancienne version, installe "+link(DOWNLOAD+"raccord.apk","le dernier APK")+" par-dessus l’existant ou relance l’assistant. Tu conserves tes préférences et tes clés locales."),
        h("Player copies", "Copies des lecteurs"),
        paragraph("Enable <b>Turn on alerts</b> under <b>Patched copies</b>. When Google Play updates the original, select <b>Update copy → Prepare → Install copy</b>. Raccord compares the installed versions locally. Android may delay or hide notifications.",
                  "Choisis <b>Activer les alertes</b> dans <b>Copies patchées</b>. Quand Google Play a mis à jour l’original, sélectionne <b>Mettre à jour la copie → Préparer → Installer la copie</b>. Raccord compare les versions installées sur la TV. Android peut retarder ou masquer une alerte."),
        note("If the player is unchanged and Raccord shows <b>Rebuild available</b>, select <b>Rebuild copy</b> to apply the new patch and launcher tile. A launcher may keep the old banner until the next restart.",
             "Quand Raccord indique <b>Patch disponible</b>, choisis <b>Recréer la copie</b> pour installer le nouveau patch et sa tuile sans changer de version du lecteur. Certains lanceurs gardent l’ancienne tuile jusqu’au prochain redémarrage."))
    add("troubleshooting", help_group, ("Troubleshooting", "Dépannage"),
        ("What did the TV actually do?", "Qu’a fait la TV ?"),
        ("Check the signal information while the video is playing. Reopening Raccord can pause the player and release the request.",
         "Vérifie les informations du signal pendant la lecture. Rouvrir Raccord peut mettre la vidéo en pause et retirer la demande."),
        faq(t("The TV stays at 60 Hz", "La TV reste à 60 Hz"),
            t("Check the list under Display, both permissions and the player's switch. A 30 fps video already fits 60 Hz. For 24 fps you need a compatible mode. Check the TV and receiver's supported modes at this resolution. Android can decline a request.",
              "Vérifie les fréquences sous Écran, les deux autorisations et le suivi du lecteur. Une vidéo à 30 i/s convient déjà à 60 Hz. Pour 24 i/s, vérifie les modes de la TV et de l’ampli à la résolution actuelle. Android peut refuser la demande.")),
        faq(t("I see no frame rate", "Je ne vois aucune cadence"),
            t("Observe a full-screen title for at least a minute. Check the selected official app. A tunneled or protected surface can withhold timing. ADB access alone cannot make those frames measurable.",
              "Observe un programme en plein écran pendant au moins une minute. Vérifie le suivi de l’application officielle. Une surface protégée ou un tunnel vidéo peuvent masquer les horodatages. ADB ne peut pas les rendre disponibles.")),
        faq(t("Why is there a black screen?", "Pourquoi un écran noir ?"),
            t("A receiver or TV may briefly lose the signal during a mode change. If it persists, stop matching and use Observe without switching until you have checked your display chain.",
              "Une TV ou un ampli peut brièvement perdre le signal pendant une bascule. Si le problème dure, arrête l’adaptation et utilise l’observation le temps de vérifier la chaîne d’affichage.")),
        faq(t("ADB says unauthorized or offline", "ADB indique unauthorized ou offline"),
            t("Unlock the TV and check its authorization dialog. Use the connection port after pairing. Do not select a different device. Leave the serial field blank to cancel.",
              "Déverrouille la TV et vérifie la demande d’autorisation. Utilise le port de connexion après l’association. Ne sélectionne pas un autre appareil. Laisse l’identifiant vide pour annuler.")),
        faq(t("A copy refuses to open", "La copie refuse de démarrer"),
            t("Check the original online first. Local copies have their own package name, data and signature. A service can refuse them. Use the original with ADB tracking if available.",
              "Teste d’abord l’original en ligne. Les copies ont leur propre paquet, leurs données et leur signature. Un service peut les refuser. Utilise alors le suivi ADB sur l’original si possible.")),
        faq(t("Why no accessibility service?", "Pourquoi pas l’accessibilité ?"),
            t("Window events do not give Raccord per-frame presentation timestamps. An accessibility service alone cannot reliably tell a 23.976 fps film from a 25 fps programme.",
              "Les événements de fenêtre ne donnent pas les horodatages de chaque image. L’accessibilité seule ne distingue pas de façon fiable un film à 23,976 i/s d’une émission à 25 i/s.")),
        paragraph(link(REPO+"/blob/main/VERIFICATION.md","Read the test report")+" or "+link(REPO+"/issues/new/choose","report a compatibility issue")+". Leave out identifiers and raw logs.",
                  link(REPO+"/blob/main/VERIFICATION.md","Voir les essais")+" ou "+link(REPO+"/issues/new/choose","signaler une incompatibilité")+". Évite les identifiants et les journaux bruts."))
    add("privacy", help_group, ("Permissions and removal", "Accès et suppression"),
        ("Control what Raccord can do", "Gérer les accès de Raccord"),
        ("The official app observer, separate copies and update checks are independent. You can stop one and continue using the others.",
         "Le suivi des originaux, les copies et la recherche de mises à jour sont indépendants. Tu peux arrêter l’un et garder les autres."),
        h("Playback timing", "Mesure de cadence"),
        paragraph("DUMP grants broad diagnostic access. Raccord reads layer names and timings locally. The one-pixel overlay accepts no remote input. Select <b>Stop matching</b> or <b>Stop observing</b> to stop the service.",
                  "DUMP donne un accès étendu aux diagnostics. Raccord lit les noms de couches et les horodatages sur la TV. La superposition d’un pixel ne capte aucune touche. Choisis <b>Arrêter l’adaptation</b> ou <b>Arrêter l’observation</b> pour couper le service."),
        h("Revoke both ADB permissions", "Retirer les deux accès ADB"),
        paragraph("Finish pending installs. Reconnect your TV, replace SERIAL with its exact authorized identifier and run the command in the extracted ZIP folder.",
                  "Termine les installations en cours. Reconnecte la TV, remplace SERIAL par son identifiant autorisé complet et lance la commande dans le dossier décompressé."),
        '<h3>macOS / Linux</h3>' + command("bash setup-tv.sh SERIAL --revoke") +
        '<h3>Windows PowerShell</h3>' + command(r".\setup-tv.ps1 -Serial SERIAL -Mode revoke"),
        h("Network and storage", "Réseau et stockage"),
        paragraph("Only Raccord's updater contacts GitHub. Timing, settings and copy keys stay on your TV. Turn off automatic checks in Settings and updates. Players and their copies keep their own network access.",
                  "Seul le module de mise à jour de Raccord contacte GitHub. Les mesures, préférences et clés restent sur la TV. Désactive la recherche automatique dans Réglages et mises à jour. Les lecteurs et leurs copies gardent leur accès réseau."),
        note("To uninstall, remove unwanted copies first, then Raccord from Android settings. Removing Raccord or clearing its storage deletes the keys for updating local copies. Originals stay installed.",
             "Pour désinstaller, enlève d’abord les copies inutiles puis Raccord via Android. Supprimer Raccord ou effacer son stockage détruit les clés de mise à jour des copies. Les originaux restent installés."))

    rate = t("fps", "i/s")
    choices = "".join(f'<button value="{v}">{t(v, v.replace(".", ","))} {rate}</button>' for v in ("23.976", "24", "25", "30"))
    demo = f'''<section id="timing">
<div class="switches" data-rates aria-label="{t("Video rate","Cadence de la vidéo")}">{choices}</div>
<div class="lanes">
<div class="track"><div><b>60 Hz</b><span id="cycles"></span></div><div class="tape"></div></div>
<div class="track"><div><b id="mode"></b><span id="equal"></span></div><div class="tape"></div></div>
</div>
<p id="explain" aria-live="polite"></p>
<div class="playback"><button id="run">{icon("play")}<span>{t("Play slowly", "Lire au ralenti")}</span></button>
<button id="step">{t("Next frame", "Image suivante")}{icon("right")}</button></div>
</section>'''
    add("demo", first, ("Timing demo", "Démonstration"),
        ("Why the refresh rate matters", "Pourquoi adapter la fréquence ?"),
        ("Each block is one video frame. Its width shows how long it stays on screen. Choose a rate, then step through six frames or play them slowly.",
         "Un bloc représente une image. Sa largeur montre combien de temps elle reste affichée. Choisis une cadence, puis avance image par image ou lance le ralenti."),
        demo,
        note("A timing illustration over six frames. It neither measures nor changes your screen. The exact starting phase may differ on a TV.",
             "Illustration sur six images. Elle ne mesure et ne change rien sur ton écran. La première image peut tomber sur un autre cycle de rafraîchissement sur la TV."),
        h("Why 23.976 is different", "Pourquoi 23,976 est différent"),
        paragraph("23.976 is shorthand for 24,000 / 1,001 frames per second. At exactly 24 Hz, the difference accumulates to one frame in roughly 42 seconds. Raccord waits for stable timing before requesting a mode.",
                  "23,976 désigne la cadence de 24 000 / 1 001 images par seconde. À 24 Hz pile, l’écart atteint une image en environ 42 secondes. Raccord attend une mesure stable avant de demander un mode."),
        paragraph(link("#match","Check the signal on your TV")+" or "+link("#install","set up matching")+".",
                  link("#match","Vérifie le signal sur la TV")+" ou "+link("#install","configure l’adaptation")+"."))
    chapters.insert(2, chapters.pop())  # Keep the demo next to setup in both navigation lists.
    nav, pages = [], []
    for group in (first, daily, help_group):
        links = "".join(f'<a href="#{key}">{icon(key)}{title}</a>' for key, g, title, *_ in chapters if group == g)
        nav.append(f'<div class="navGroup"><strong>{group}</strong>{links}</div>')
    for i, (key, group, title, heading, intro, content) in enumerate(chapters):
        prev = chapters[i-1] if i else None
        nxt = chapters[i+1] if i+1 < len(chapters) else None
        previous = f'<a href="#{prev[0]}">{icon("left")}{prev[2]}</a>' if prev else ''
        forward = f'<a class="next" href="#{nxt[0]}">{nxt[2]}{icon("right")}</a>' if nxt else ''
        pages.append(f'''<article id="{key}" data-title="{title}" tabindex="-1">
<div class="crumb">{icon("start")}{group} <span>/</span> {title}</div>
<h1>{heading}</h1><p class="intro">{intro}</p>
{content}
<nav class="pagination">{previous}{forward}</nav>
</article>''')
    other = t("fr", "en")
    search = t("Search", "Rechercher")
    close = t("Close", "Fermer")
    index = t("Chapters", "Chapitres")
    theme = t("Theme", "Thème")
    return f'''<!doctype html>
<!-- Generated by tools/guide.py. Edit the shared source. -->
<html lang="{language}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="color-scheme" content="light dark">
<title>Raccord · {t("Illustrated guide", "Guide illustré")}</title>
<meta name="description" content="{t("Install Raccord, match Android TV refresh rates to video and manage player updates.", "Installer Raccord, adapter la fréquence de la TV à la vidéo et gérer les mises à jour des lecteurs.")}">
<link rel="icon" href="../icon.svg" type="image/svg+xml">
<script>try{{const theme=localStorage.getItem('raccord-theme');if(['dark','light'].includes(theme))document.documentElement.dataset.theme=theme}}catch{{}}</script>
<link rel="stylesheet" href="../guide.css">
<script defer src="../guide.js"></script>
</head>
<body>
<a class="skip" href="#content">{t("Skip to content","Aller au contenu")}</a>
<header><div class="bar">
<div class="identity"><button id="menu" class="icon" aria-label="{index}" aria-controls="chapters" aria-expanded="false">{icon("menu")}</button>
<a class="brand" href="#start"><img src="../icon.svg" width="36" height="36" alt="">Raccord</a></div>
<nav id="modes" class="switches" aria-label="{t("Sections","Rubriques")}"><a href="#start">{icon("start")}Guide</a>
<a href="#demo">{icon("demo")}{t("Demo", "Démo")}</a></nav>
<div class="actions">
<a id="locale" href="../{other}/index.html" lang="{other}" title="{t("Français", "English")}">{t("FR", "EN")}</a>
<label class="icon" for="theme" title="{theme}">{icon("appearance")}<select id="theme" aria-label="{theme}">
<option value="system">{t("System", "Système")}</option><option value="light">{t("Light", "Clair")}</option><option value="dark">{t("Dark", "Sombre")}</option></select></label>
<a href="{REPO}" class="source">GitHub {icon("link")}</a>
</div></div></header>
<div class="layout">
<nav id="chapters" aria-label="{index}">
<label class="find">{icon("search")}<input type="search" id="find" aria-label="{search}" placeholder="{search}"><kbd>/</kbd></label>
<p id="none" hidden>{t("No results", "Aucun résultat")}</p>
{"".join(nav)}
<a class="download" href="{DOWNLOAD}raccord.apk">{icon("install")}{t("Download APK", "Télécharger l’APK")}</a>
</nav>
<main id="content" tabindex="-1">
{"".join(pages)}
<footer>Raccord · Android TV <a href="{REPO}/releases">{t("Releases","Versions")}</a><a href="{REPO}">GitHub {icon("link")}</a></footer>
</main></div>
<dialog id="viewer"><form method="dialog"><button class="icon" aria-label="{close}">{icon("close")}</button></form>
<img alt="" width="1280" height="720"></dialog>
</body></html>
'''


def entry(base, title):
    return f'''<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="color-scheme" content="light dark"><title>Raccord · {title}</title>
<link rel="icon" href="{base}icon.svg">
<script>
let lang = navigator.language.toLowerCase().startsWith("fr") ? "fr" : "en";
try {{ const saved = localStorage.getItem("raccord-language"); if (["en","fr"].includes(saved)) lang = saved; }} catch {{}}
location.replace("{base}" + lang + "/index.html" + location.hash);
</script>
</head><body><h1>Raccord</h1><p><a href="{base}en/index.html">English guide</a> ·
<a lang="fr" href="{base}fr/index.html">Guide en français</a></p></body></html>
'''


if __name__ == "__main__":
    for lang in ("en", "fr"):
        (DOCS / lang).mkdir(parents=True, exist_ok=True)
        (DOCS / lang / "index.html").write_text(guide(lang), encoding="utf-8")
    (DOCS / "index.html").write_text(entry("", "Guide"), encoding="utf-8")
    (ROOT / "Start.html").write_text(entry("docs/", "Offline guide"), encoding="utf-8")
    shutil.copyfile(ROOT / "assets/icon.svg", DOCS / "icon.svg")
