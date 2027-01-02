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
    "patches": "M7 3v5m10-5v5M5 8h14v4a7 7 0 0 1-14 0ZM12 19v3",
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
        ("Why does a smooth pan hitch?", "Pourquoi un panoramique accroche-t-il ?"),
        ("The film moves at one speed. Your screen refreshes at another. Raccord follows the video and asks Android for a compatible refresh rate. Here are three things to look for.",
         "Le film avance à son rythme et la TV se rafraîchit au sien. Raccord suit la vidéo et demande à Android une fréquence compatible. Voici trois effets que tu peux repérer."),
        '<div class="symptoms">' + ''.join(
            f'<a href="#demo-{key}"><b>{t(en,fr)}{icon("right")}</b><span>{t(body,description)}</span></a>'
            for key, en, fr, body, description in [
                ("judder", "Judder", "Judder", "A film pan seems to speed up and slow down with every other frame.",
                 "Un panoramique semble accélérer puis ralentir une image sur deux."),
                ("micro", "Micro-stutters", "Micro-saccades", "Motion looks fine for a while, then catches for an instant.",
                 "Tout paraît fluide, puis le mouvement accroche un court instant."),
                ("pacing", "Uneven frame pacing", "Cadence irrégulière", "A scrolling title advances in uneven steps even at a constant frame rate.",
                 "Un générique défile par pas inégaux malgré une cadence vidéo stable.")
            ]) + '</div>',
        shot("home", "Raccord on Android TV. The test display offers only 60 Hz.", "Raccord sur Android TV. L’écran de test propose uniquement 60 Hz."),
        h("Which route suits you?", "Quel parcours choisir ?"),
        paragraph("For <b>Prime Video and Disney+</b>, "+link("#copies","make a separate copy on the TV")+" to prepare the display before playback. No computer needed. The service may refuse a copy. You can also customize "+link("#prime","the Prime menu")+".",
                  "Pour <b>Prime Video et Disney+</b>, "+link("#copies","crée une copie sur la TV")+" pour préparer l’écran avant la lecture. Aucun ordinateur nécessaire. Le service peut refuser une copie. Tu peux aussi personnaliser "+link("#prime","le menu Prime")+"."),
        paragraph("For <b>Netflix</b>, or to measure frame times in all three official apps, "+link("#install", "set up ADB once")+" on a computer. Then use your remote.",
                  "Pour <b>Netflix</b> ou pour mesurer la cadence des trois applications officielles, "+link("#install", "configure ADB une fois")+" sur ordinateur. La télécommande suffit ensuite."),
        note("You need Android TV 8 or later. Switching requires a compatible mode at your current resolution. The TV, box and receiver all matter.",
             "Il faut Android TV 8 ou plus récent. La bascule demande une fréquence compatible à la résolution actuelle. La TV, le boîtier et l’ampli entrent tous en jeu."))

    def choices(attr, pairs):
        return f'<div class="switches" data-{attr}>' + "".join(
            f'<button value="{value}">{text}</button>' for value, text in pairs) + '</div>'

    def panel(title, *parts):
        return f'<section data-stage><h2 tabindex="-1">{t(*title)}</h2>' + "".join(parts) + '</section>'

    def example(title, *fields):
        return ('<div class="sample"><small>' + t("Example only · use your TV’s numbers", "Exemple fictif · utilise les numéros de ta TV") +
                '</small><b>' + t(*title) + '</b>' + ''.join('<div><span>' + t(*label) +
                '</span><strong>' + value + '</strong></div>' for label, value in fields) + '</div>')

    systems = choices("os", (("windows", "Windows"), ("mac", "macOS"), ("linux", "Linux")))
    for name, shell, opening, paste, unpack in (
        ("windows", "PowerShell",
         ("Press the <kbd>Windows</kbd> key, type <b>PowerShell</b> and open <b>Windows PowerShell</b>. Use a normal window.",
          "Appuie sur la touche <kbd>Windows</kbd>, tape <b>PowerShell</b> et ouvre <b>Windows PowerShell</b>. Une fenêtre normale suffit."),
         ("Click inside the blue or black window. Press <kbd>Ctrl</kbd> + <kbd>V</kbd> or right-click. Press <kbd>Enter</kbd>.",
          "Clique dans la fenêtre bleue ou noire. Appuie sur <kbd>Ctrl</kbd> + <kbd>V</kbd> ou fais un clic droit. Appuie sur <kbd>Entrée</kbd>."),
         ("In Downloads, right-click the ZIP, select <b>Extract All</b>, then <b>Extract</b>. Open the folder containing <b>Start.html</b>. Click the address bar at the top, type <b>powershell</b>, press Enter and paste this line.",
          "Dans Téléchargements, clic droit sur le ZIP, puis <b>Extraire tout</b> et <b>Extraire</b>. Dans le dossier qui contient <b>Start.html</b>, clique dans la barre d’adresse tout en haut, tape <b>powershell</b>, valide avec Entrée et colle cette ligne.")),
        ("mac", "Terminal",
         ("Press <kbd>⌘</kbd> + <kbd>Space</kbd>. Type <b>Terminal</b> in Spotlight and press Return. A small text window opens.",
          "Appuie sur <kbd>⌘</kbd> + <kbd>Espace</kbd>. Dans Spotlight, tape <b>Terminal</b> et appuie sur Retour. Une petite fenêtre de texte s’ouvre."),
         ("Click in Terminal, press <kbd>⌘</kbd> + <kbd>V</kbd>, then Return.",
          "Clique dans Terminal, appuie sur <kbd>⌘</kbd> + <kbd>V</kbd>, puis sur Retour."),
         ("Double-click the ZIP in Downloads. In Finder, open the folder containing <b>Start.html</b>. In Terminal, type <code>cd</code>, add a space, drag the folder from Finder into Terminal and press Return. Paste this line.",
          "Double-clique sur le ZIP dans Téléchargements. Repère le dossier qui contient <b>Start.html</b> dans le Finder. Dans Terminal, tape <code>cd</code>, ajoute une espace, fais glisser ce dossier dans Terminal et appuie sur Retour. Colle cette ligne.")),
        ("linux", "Terminal",
         ("Open the applications menu and search for <b>Terminal</b>. On many desktops <kbd>Ctrl</kbd> + <kbd>Alt</kbd> + <kbd>T</kbd> opens it directly.",
          "Dans le menu des applications, cherche <b>Terminal</b>. Sur de nombreux bureaux, <kbd>Ctrl</kbd> + <kbd>Alt</kbd> + <kbd>T</kbd> l’ouvre directement."),
         ("Click in Terminal and press <kbd>Ctrl</kbd> + <kbd>Shift</kbd> + <kbd>V</kbd>, then Enter.",
          "Clique dans Terminal et appuie sur <kbd>Ctrl</kbd> + <kbd>Maj</kbd> + <kbd>V</kbd>, puis sur Entrée."),
         ("In Downloads, right-click the ZIP and choose <b>Extract here</b>. Open the folder containing <b>Start.html</b>. Right-click empty space and choose <b>Open in Terminal</b>. Paste this line.",
          "Dans Téléchargements, clic droit sur le ZIP puis <b>Extraire ici</b>. Ouvre le dossier qui contient <b>Start.html</b>. Clic droit dans une zone vide, puis <b>Ouvrir dans un terminal</b>. Colle cette ligne."))):
        online = ("irm " + DOWNLOAD + "install.ps1 | iex" if name == "windows"
                  else "curl -fsSL " + DOWNLOAD + "install.sh | sh")
        disk = r".\setup-tv.ps1" if name == "windows" else "bash setup-tv.sh --guide"
        systems += (f'<section data-platform="{name}">' +
                    steps(opening, ("Use <b>Copy</b> below. This line downloads and runs Raccord’s installer from GitHub. Only run it if you trust the project.",
                                    "Clique sur <b>Copier</b> ci-dessous. Cette ligne télécharge et lance l’assistant de Raccord depuis GitHub. Fais-le uniquement si tu fais confiance au projet.")) +
                    command(online) + paragraph(*paste) +
                    f'<details><summary>{t("Using the ZIP in ", "Avec le ZIP dans ")}{shell}{icon("right")}</summary>' +
                    paragraph("Download " + link(DOWNLOAD+"raccord.zip", "raccord.zip") + " if needed. " + unpack[0],
                              "Si besoin, télécharge " + link(DOWNLOAD+"raccord.zip", "raccord.zip") + ". " + unpack[1]) +
                    command(disk) + paragraph("With internet access, the assistant can do the rest. To prepare for an offline TV, download "+link(SDK, "Platform-Tools from Google")+" on a connected computer. Choose the same operating system as the computer you’ll use with the TV. Extract that ZIP too. Copy the entire <b>platform-tools</b> folder into the folder containing <b>Start.html</b>. You should see both names side by side.",
                                              "Si l’ordinateur est connecté à Internet, l’assistant s’occupe de la suite. Pour tout préparer à l’avance hors ligne, télécharge aussi "+link(SDK, "Platform-Tools chez Google")+" depuis un ordinateur connecté. Choisis le système de l’ordinateur qui servira à l’installation. Décompresse ce deuxième ZIP. Copie son dossier <b>platform-tools</b> entier dans le dossier qui contient <b>Start.html</b>. Les deux noms doivent apparaître côte à côte.") +
                    '</details></section>')

    channels = choices("channel", (("network", t("1 · Network / SHIELD", "1 · Réseau / SHIELD")),
                                     ("wireless", t("2 · Pairing code", "2 · Code d’association")),
                                     ("usb", "3 · USB"), ("ready", t("4 · Connected", "4 · Déjà connecté"))))
    ip_port = ("IP address & port", "Adresse IP et port")
    channels += ('<section data-route="network">' +
        steps(("On the computer, type <b>1</b> and press Enter. On the TV, turn on <b>Network debugging</b>. Only do this on your trusted home network.",
               "Sur l’ordinateur, tape <b>1</b> et valide. Sur la TV, active <b>Débogage réseau</b>. Fais-le uniquement sur ton réseau privé à la maison."),
              ("Find the four groups of digits below the switch. If they are missing, go to <b>Settings → Network & Internet</b> and select your active network. Look for <b>IP address</b>.",
               "Repère les quatre groupes de chiffres sous l’interrupteur. S’ils manquent, ouvre <b>Paramètres → Réseau et Internet</b>, puis ton réseau actuel. Cherche <b>Adresse IP</b>.")) +
        example(("Network debugging", "Débogage réseau"), (ip_port, '192.0.2.8<em>:5555</em>')) +
        paragraph("Type your TV’s address in the computer window and press Enter. Include the colon and number if shown. With an address alone the installer adds <b>5555</b>, the usual network port. No pairing code is needed on this route.",
                  "Recopie l’adresse de ta TV dans la fenêtre de l’ordinateur et valide. Si elle inclut les deux-points et un nombre, recopie-les aussi. Sinon l’assistant ajoute <b>5555</b>, le port habituel. Pas de code à saisir ici.") +
        '</section><section data-route="wireless">' +
        steps(("Type <b>2</b> on the computer. Open <b>Wireless debugging</b> on the TV, enable it for your home Wi-Fi, then select <b>Pair device with pairing code</b>. Keep the box open.",
               "Tape <b>2</b> sur l’ordinateur. Ouvre <b>Débogage sans fil</b> sur la TV, active-le pour ton Wi-Fi privé, puis choisis <b>Associer avec un code</b>. Garde cette fenêtre ouverte."),
              ("Type the <b>IP address and port</b> in that box on the computer. Press Enter. At <b>Enter pairing code</b>, type the six digits on the TV and press Enter. Never share them or enter them on a website.",
               "Recopie sur l’ordinateur <b>l’adresse IP et le port</b> de cette fenêtre, puis valide. À <b>Enter pairing code</b>, tape les six chiffres de la TV et valide. Garde ce code privé. Ne le saisis jamais sur un site.")) +
        example(("Pairing window", "Fenêtre d’association"), (ip_port, '192.0.2.8<em>:38000</em>'),
                (("Pairing code", "Code d’association"), '••• •••')) +
        paragraph("<b>Now go back one screen.</b> After pairing, look at the main Wireless debugging page. Type the address again, this time with the <b>connection port</b>. It’s the number after the colon. It changes.",
                  "<b>Reviens maintenant à l’écran précédent.</b> Après l’association, regarde la page Débogage sans fil. Recopie l’adresse avec le <b>port de connexion</b>. C’est le nombre après les deux-points. Il change.") +
        example(("Wireless debugging", "Débogage sans fil"), (ip_port, '192.0.2.8<em>:39000</em>')) +
        faq(t("The code expired", "Le code a expiré"),
            t("Open a new pairing window on the TV and restart the installer. Both the code and the port can change.",
              "Ouvre une nouvelle fenêtre d’association sur la TV et relance l’assistant. Le code et le port peuvent changer.")) +
        '</section><section data-route="usb">' +
        paragraph("Type <b>3</b> and enable <b>USB debugging</b>. Check the manufacturer’s instructions for a port and a data cable that connect this TV or box to a computer. Many TV ports only accept accessories. A charging cable alone won’t work.",
                  "Tape <b>3</b> et active <b>Débogage USB</b>. Utilise le port et le câble de données indiqués par le fabricant pour relier ce modèle à un ordinateur. Beaucoup de TV ne gèrent que les accessoires. Un câble de charge seul ne suffit pas.") +
        paragraph("Connect the cable and look at the TV. If Windows needs a driver, use the device maker’s support site. If your TV only has accessory ports, use the network options when available.",
                  "Branche le câble et regarde la TV. Si Windows demande un pilote, utilise le site du fabricant. Si la TV n’a que des ports pour accessoires, utilise une des options réseau disponibles.") +
        '</section><section data-route="ready">' +
        paragraph("Choose <b>4</b> only if the computer already sees the TV in ADB. Pairing alone is not a connection. With a pairing code, use option 2 if the TV is missing.",
                  "Choisis <b>4</b> uniquement si l’ordinateur voit déjà la TV dans ADB. L’association seule ne suffit pas pour se connecter. Si ta TV utilise un code et reste absente, reprends l’option 2.") +
        '</section>')

    def check(en, fr):
        return '<p class="checkpoint">' + icon("right") + t(en, fr) + '</p>'

    stages = [
        panel(("Start on your computer", "Sur ton ordinateur"),
              paragraph("Which computer are you using? If you’re reading on a phone, open <b>moukrea.github.io/Raccord/</b> on the computer, then choose <b>Installation</b>.",
                        "Quel ordinateur utilises-tu ? Si tu lis ce guide sur téléphone, ouvre <b>moukrea.github.io/Raccord/</b> sur l’ordinateur, puis choisis <b>Installation</b>."),
              systems,
              check("You should see “Raccord · Android TV” and a language prompt. Leave that window open.",
                    "Tu dois voir « Raccord · Android TV » et un choix de langue. Garde la fenêtre ouverte."),
              faq(t("The command is blocked", "La commande est bloquée"),
                  t("Check the computer has Internet access and that the whole line was copied. If your organization blocks scripts, keep its security settings and use an authorized computer or the local copy route.",
                    "Vérifie la connexion Internet et que toute la ligne est collée. Si ton organisation bloque les scripts, garde ses réglages de sécurité et utilise un ordinateur autorisé ou les copies locales."))),
        panel(("Tell the installer what to do", "Choisis ce que fera l’assistant"),
              steps(("Choose <b>E</b> for English or <b>F</b> for French. Press Enter after each answer.",
                     "Tape <b>F</b> pour le français. Valide chaque réponse avec la touche Entrée."),
                    ("Choose <b>1 · Install and match automatically</b> for the three official apps. You can also choose 2 to measure only, 3 to install without new permissions, or 4 to remove the permissions.",
                     "Choisis <b>1 · Installer et adapter automatiquement</b> pour les trois applis officielles. Le choix 2 mesure seulement, le 3 installe sans nouvelle autorisation et le 4 retire les autorisations."),
                    ("If asked, read the "+link("https://developer.android.com/studio/terms","Android SDK terms")+". Type <b>1</b> only if you accept. The installer downloads "+link(SDK, "Google’s connection tool (ADB)")+" and verifies the file. If you already have ADB, this question is skipped.",
                     "Si l’assistant le demande, lis les "+link("https://developer.android.com/studio/terms","conditions du SDK Android")+". Tape <b>1</b> si tu acceptes. L’assistant télécharge et vérifie "+link(SDK,"l’outil de connexion de Google (ADB)")+". La question n’apparaît pas si tu as déjà ADB.")),
              check("When the connection choices appear, pick up the TV remote. Leave the installer waiting.",
                    "Quand les choix de connexion apparaissent, laisse l’assistant ouvert. Prends la télécommande.")),
        panel(("Reveal the TV’s developer menu", "Fais apparaître le menu caché de la TV"),
              steps(("Press <b>Home</b> on the remote. Open the gear at the top right. On Google TV, select your profile and <b>All settings</b> if needed.",
                     "Appuie sur <b>Accueil</b> sur la télécommande. Ouvre la roue dentée en haut à droite. Sur Google TV, passe si besoin par ton profil puis <b>Tous les paramètres</b>."),
                    ("On a SHIELD, choose <b>Device Preferences → About</b>. On many other TVs, choose <b>System → About</b>. Scroll down to <b>Build</b> or <b>Android TV OS build</b>.",
                     "Sur SHIELD, choisis <b>Préférences relatives à l’appareil → À propos</b>. Sur beaucoup d’autres TV, ouvre <b>Système → À propos</b>. Descends jusqu’à <b>Build</b> ou <b>Build de l’OS Android TV</b>."),
                    ("Leave that line highlighted. Press the centre <b>OK</b> button <b>seven times</b>. If a message says you’re already a developer, you’re done.",
                     "Laisse cette ligne sélectionnée. Appuie <b>sept fois</b> sur le bouton central <b>OK</b>. Si la TV dit que tu es déjà développeur, c’est bon.")),
              '<div class="build-example"><span><small>'+t("About", "À propos")+'</small>Build</span><strong>OK × 7</strong></div>',
              check("Press Back once. Scroll down in System or Device Preferences and open Developer options.",
                    "Appuie une fois sur Retour. Dans Système ou Préférences relatives à l’appareil, descends jusqu’à Options pour les développeurs et ouvre ce menu."),
              faq(t("I don’t see the menu", "Je ne vois pas ce menu"),
                  t("Reopen Settings. Check that the TV confirmed developer mode, and look near the bottom of Device Preferences. Some managed profiles and devices hide this option. Use the main TV profile if you own the device.",
                    "Rouvre les paramètres. Vérifie que la TV a confirmé le mode développeur et regarde tout en bas des préférences. Certains profils ou appareils masquent cette option. Sur ta TV, utilise le profil principal."))),
        panel(("Choose the connection shown on the TV", "Choisis selon ce que la TV affiche"),
              paragraph("Match the menu name to a button below. Type the same number in the installer. For network routes, put the TV and computer on your home network. Avoid guest Wi-Fi.",
                        "Repère le nom du menu et choisis le bouton correspondant ci-dessous. Tape le même numéro dans l’assistant. En réseau, utilise ta box Internet pour les deux appareils. Évite le Wi-Fi invité."),
              channels,
              check("ADB now tries to connect. Watch the TV for a request from your computer.",
                    "ADB essaie maintenant de se connecter. Regarde si une demande apparaît sur la TV."),
              faq(t("Only USB debugging is listed", "Je vois uniquement Débogage USB"),
                  t("Wireless pairing is generally available on Android TV 13 and later. Some older devices offer a separate Network debugging switch. Check your manufacturer’s instructions before using a cable. "+link("https://developer.android.com/tools/adb","Android’s connection guide"),
                    "L’association sans fil est généralement disponible à partir d’Android TV 13. Certains appareils plus anciens ont un réglage Débogage réseau. Avant d’utiliser un câble, vérifie la notice du fabricant. "+link("https://developer.android.com/tools/adb","Guide de connexion Android")))),
        panel(("Confirm the right TV", "Vérifie que c’est la bonne TV"),
              steps(("If asked to allow debugging, confirm on the TV only if you just started this connection. The prompt may say <b>USB debugging</b> even over the network. A permanent authorization is optional.",
                     "Si la TV demande d’autoriser le débogage, confirme seulement si tu viens de lancer cette connexion. Le message peut parler de <b>débogage USB</b> même en réseau. Tu peux laisser décochée l’autorisation permanente."),
                    ("Back on the computer, type <b>R</b> then Enter to refresh. Look for your TV’s name or the exact address you typed. Enter its <b>list number</b>. Press Enter without typing anything to cancel if you’re unsure.",
                     "Sur l’ordinateur, tape <b>R</b> puis Entrée pour actualiser. Repère le nom de ta TV ou l’adresse que tu as tapée. Saisis son <b>numéro dans la liste</b>. Au moindre doute, valide une ligne vide pour annuler."),
                    ("Check the address one last time. Option 1 installs Raccord, grants broad Android diagnostic access (<b>DUMP</b>) to read video timing, and permits a one-pixel overlay to request a refresh rate. Type <b>1</b> to confirm.",
                     "Revérifie l’adresse. Le choix 1 installe Raccord, donne un accès étendu aux diagnostics Android (<b>DUMP</b>) pour lire la cadence et autorise une fenêtre d’un pixel à demander une fréquence. Tape <b>1</b> pour confirmer.")),
              example(("The list on your computer", "La liste sur ton ordinateur"),
                      (("1   Living room TV", "1   TV du salon"), "192.0.2.8<em>:39000</em>"),
                      (("Select this TV", "Sélectionner cette TV"), "1 + "+t("Enter","Entrée"))) +
              check("Wait for the instruction to open Raccord. “Success” alone only confirms installation.",
                    "Attends le message qui demande d’ouvrir Raccord. « Success » confirme seulement l’installation."),
              faq(t("The TV isn’t on the list", "Ma TV n’est pas dans la liste"),
                  t("“Unauthorized” means the TV still needs your approval. For “offline”, wake it, reconnect and press R. If the address changed, cancel, restart and use the new connection port. Never select a different device to try it.",
                    "« Unauthorized » signifie que la TV attend ton accord. Pour « offline », réveille-la, reconnecte-la puis tape R. Si l’adresse a changé, annule et relance avec le nouveau port de connexion. Ne choisis jamais un autre appareil pour essayer."))),
        panel(("Start matching with the remote", "Passe à la télécommande"),
              steps(("Switch off the debugging option you enabled. You can disconnect the computer. On the TV, press <b>Home → Apps → Raccord</b>. Reopen it if it closed during installation.",
                     "Désactive l’option de débogage que tu as activée. Tu peux déconnecter l’ordinateur. Sur la TV, ouvre <b>Accueil → Applications → Raccord</b>. Relance l’appli si elle s’est fermée pendant l’installation."),
                    ("Choose <b>Match frame rate</b>. To check your permissions, open <b>ADB setup and permissions</b>. If only Display over apps is missing, select <b>Allow display overlay</b> and turn on Raccord.",
                     "Choisis <b>Adapter automatiquement</b>. Pour vérifier les autorisations, ouvre <b>Guide ADB et autorisations</b>. Si seule la superposition manque, choisis <b>Autoriser la superposition</b> puis active Raccord."),
                    ("Play a film in the official app. Check the TV or receiver’s signal info during playback. A short black screen can occur at the change.",
                     "Lance un film dans l’appli officielle. Pendant la lecture, consulte les informations du signal sur la TV ou l’ampli. Un écran noir très bref peut accompagner la bascule.")),
              check("If the screen already matches, it stays as it is. Raccord needs usable timings and a compatible mode.",
                    "Si l’écran est déjà à la bonne fréquence, il y reste. Raccord a besoin de mesures exploitables et d’un mode compatible."),
              paragraph(link("#match","Check a real video")+" · "+link("#troubleshooting","Troubleshoot")+" · "+link("#privacy","Remove access"),
                        link("#match","Vérifier sur une vidéo")+" · "+link("#troubleshooting","Dépannage")+" · "+link("#privacy","Retirer les autorisations")))
    ]
    install = ('<div id="walkthrough"><div class="steps-bar" hidden><div class="stage-links">' +
               ''.join(f'<button value="{i}" aria-label="{i+1} · {t(*label)}">{i+1}<span>{t(*label)}</span></button>'
                       for i, label in enumerate([("Computer","Ordinateur"),("Installer","Assistant"),("TV","TV"),
                                                   ("Connect","Connexion"),("Confirm","Accord"),("Play","Lecture")])) +
               '</div><button id="expand">' + t("All steps","Tout voir") + '</button></div>' +
               ''.join(stages) + '<div class="stage-nav" hidden><button id="previous">' +
               icon("left") + t("Previous", "Retour") + '</button><button id="advance">' +
               t("Next step", "Continuer") + icon("right") + '</button></div></div>')
    add("install", first, ("Installation", "Installation"),
        ("Set up the official apps", "Configurer les applications officielles"),
        ("Keep Netflix, Prime Video and Disney+ from Google Play. Have a computer with internet access, the remote and your TV ready. The installer can get Google’s connection tool for you.",
         "Garde Netflix, Prime Video et Disney+ du Play Store. Prépare un ordinateur connecté à Internet, ta télécommande et ta TV. L’assistant peut télécharger l’outil de connexion de Google pour toi."),
        install, h("Already on the TV?", "Raccord est déjà sur ta TV ?"),
        paragraph("The same installer sets the permissions. Open <b>ADB setup and permissions</b> in Raccord to follow along. "+link("#copies","For copies only, skip the computer setup")+".",
                  "Le même assistant donne les autorisations. Dans Raccord, ouvre <b>Guide ADB et autorisations</b> pour suivre les étapes. "+link("#copies","Pour les copies seules, passe directement au guide sans ADB")+"."),
        '<details class="tour"><summary>'+t("See the four TV screens", "Voir les quatre écrans de la TV")+icon("right")+'</summary>'+
        shot("setup", "Scan the QR code or open the guide on your computer.", "Scanne le QR code ou ouvre le guide sur ton ordinateur.")+
        shot("setup-2", "Find the developer menu.", "Trouve le menu développeur.")+
        shot("setup-3", "Match the connection to the number in the installer.", "Choisis le numéro correspondant au mode de connexion.")+
        shot("setup-4", "Raccord checks each permission on the TV.", "Raccord vérifie chaque autorisation sur la TV.")+'</details>')

    add("match", daily, ("Match frame rate", "Adapter la fréquence"),
        ("Check a title, then let Raccord follow it", "Mesurer un programme puis activer le suivi"),
        ("You never have to choose a fixed rate for an app. The next video can use a different mode.",
         "Tu n’as pas à choisir une fréquence fixe par application. La vidéo suivante peut utiliser un autre mode."),
        paragraph("Start on the app you want to configure. Press OK to open its page. The <b>Include in automatic tracking</b> switch controls only the original. Press Back, then Right for the controls shared by all three services.",
                  "Choisis l’application à régler sur l’accueil. Appuie sur OK pour ouvrir sa fiche. <b>Suivi de l’application officielle</b> concerne uniquement l’original. Appuie sur Retour, puis sur la flèche droite pour retrouver les commandes communes aux trois services."),
        shot("netflix", "Netflix uses its official app. Start matching here or on the home screen.", "Netflix utilise l’application officielle. Lance l’adaptation ici ou depuis l’accueil."),
        steps(("Open <b>Observe without switching</b>. Start a title in the official app and let it run for a minute, past the opening animation.",
               "Choisis <b>Observer sans changer l’écran</b>. Lance une vidéo dans l’application officielle et laisse-la tourner une minute, au-delà de l’animation d’ouverture."),
              ("Reopen Raccord and look for <b>Last reading</b>. Raccord keeps the last stable measurement for this session when a small preview starts. Distinguishing 23.976 from 24 can take time.",
               "Rouvre Raccord et consulte <b>Dernière mesure</b>. Raccord garde la dernière valeur stable de cette session même si un petit aperçu démarre. Distinguer 23,976 de 24 peut prendre du temps."),
              ("Choose <b>Match frame rate</b>. Play the title again. Check the TV or receiver's signal information during playback. A short black screen can accompany an HDMI change.",
               "Choisis <b>Adapter automatiquement</b>. Relance le programme. Vérifie le signal sur la TV ou l’ampli pendant la lecture. Un bref écran noir peut accompagner le changement HDMI."),
              ("Stop playback. Raccord releases its request. Android decides the resulting mode. Enable <b>Start at boot</b> to resume tracking after a restart.",
               "Arrête la lecture. Raccord retire sa demande. Android choisit le mode de retour. Active <b>Relancer au démarrage</b> pour reprendre le suivi après un redémarrage.")),
        note("The official observer sees frames after playback starts. It skips HDMI interruptions in Prime Video and Disney+. It also leaves the display alone when a Prime preview looks like a film. For an earlier switch, "+link("#copies","use a supported copy")+".",
             "Le suivi des originaux mesure les images après le début de la lecture. Il évite les coupures HDMI sur Prime Video et Disney+. Il laisse aussi la fréquence inchangée quand un aperçu Prime ressemble à un film. Pour une bascule plus tôt, "+link("#copies","utilise une copie compatible")+"."),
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
        h("Install Raccord without ADB", "Installer Raccord sans ADB"),
        steps(("On the TV, install the official player from Google Play. If Raccord is already installed, go to the next section.",
               "Sur la TV, installe le lecteur officiel depuis Google Play. Si tu as déjà Raccord, passe au paragraphe suivant."),
              ("Download "+link(DOWNLOAD+"raccord.apk", "raccord.apk")+" with a TV browser, or copy that file to a USB drive, plug it into the TV and open the drive with a file manager you trust.",
               "Télécharge "+link(DOWNLOAD+"raccord.apk", "raccord.apk")+" avec un navigateur sur la TV. Tu peux aussi copier ce fichier sur une clé USB, la brancher à la TV et l’ouvrir avec un gestionnaire de fichiers de confiance."),
              ("Select <b>raccord.apk</b>. If Android blocks the installation, open <b>Settings</b> from that message, allow the browser or file manager to install unknown apps, go back and choose <b>Install</b>. Turn that permission off again afterwards.",
               "Ouvre <b>raccord.apk</b>. Si Android bloque l’installation, choisis <b>Paramètres</b> dans le message et autorise ce navigateur ou ce gestionnaire à installer des applications inconnues. Reviens en arrière, choisis <b>Installer</b> puis retire cette autorisation.")),
        h("Create your first copy", "Créer ta première copie"),
        steps(
              ("Select <b>Prime Video</b> or <b>Disney+</b> on the home screen. Choose <b>Create copy</b>. On the next page, choose <b>Create copy → Prepare</b>. Raccord verifies the publisher and builds on the TV.",
               "Sur l’accueil, choisis <b>Prime Video</b> ou <b>Disney+</b>. Ouvre <b>Créer la copie</b>. Sur la page suivante, choisis <b>Créer la copie → Préparer</b>. Raccord vérifie l’éditeur et prépare la copie sur la TV."),
              ("Allow Raccord to install apps if requested. Return, select <b>Install copy</b> and confirm in Android. The copy has separate storage. Sign-in or playback may fail.",
               "Si nécessaire, autorise Raccord à installer des applications. Reviens, sélectionne <b>Installer la copie</b> et confirme dans Android. Le stockage est séparé. La connexion ou la lecture peuvent échouer."),
              ("Look for the white Raccord mark under the service logo. A neutral tile with the player's name replaces unsupported banners. The copy has its own frame rate switch.",
               "Repère la signature blanche Raccord sous le logo du service. Une tuile neutre au nom du lecteur remplace les bannières incompatibles. La copie a son propre interrupteur d’adaptation.")),
        shot("disney", "The left column opens the player or manages its copy. The right column controls patches for this copy.", "À gauche, ouvre le lecteur ou gère sa copie. À droite, règle les patchs de cette copie."),
        h("Start a film", "Lancer un film"),
        paragraph("Already using a copy? After updating Raccord, open the player’s page. If a patch is available, choose <b>Update copy → Rebuild copy → Prepare → Install copy</b>. Keep your original apps and Raccord’s data.",
                  "Tu utilises déjà une copie ? Après la mise à jour de Raccord, ouvre la fiche du lecteur. Si un patch est disponible, choisis <b>Mettre à jour la copie → Recréer la copie → Préparer → Installer la copie</b>. Garde tes originaux et les données de Raccord."),
        steps(("Enable <b>Frame rate matching</b> under the built-in patches. Open the tile with the white mark. Pick an included film and start playback. A short black screen can accompany the change.",
               "Dans les patchs intégrés, active <b>Adapter la fréquence d’affichage</b>. Ouvre la tuile avec la marque blanche. Choisis un film inclus et lance la lecture. Il peut y avoir un bref écran noir."),
              ("<b>Disney+</b> can show the title page briefly, then reopen the full-screen player. Wait a few seconds. Press Back to cancel.",
               "<b>Disney+</b> peut repasser brièvement par la fiche, puis rouvrir le lecteur en plein écran. Patiente quelques secondes. Retour annule la transition."),
              ("<b>Prime Video</b> may return to the title. If a message asks you to, check the selection and press <b>Play</b> or <b>Resume</b> again. You have about half a minute. Moving away releases the mode.",
               "<b>Prime Video</b> peut revenir à la fiche. Si le message le demande, vérifie le bouton sélectionné et choisis à nouveau <b>Lecture</b> ou <b>Reprendre</b>. Tu as environ trente secondes. Si tu te déplaces, Raccord libère la fréquence.")),
        note("Playback continues directly if the display already matches. If you see an HDMI error or the player closes, switch off matching for that copy, reopen it and test the original as well.",
             "Si la fréquence convient déjà, la lecture démarre directement. En cas d’erreur HDMI ou de fermeture du lecteur, désactive l’adaptation pour cette copie, rouvre-la puis teste aussi l’original."),
        h("Let Prime resume after a switch", "Reprendre automatiquement sur Prime"),
        note("Experimental and off by default. A visual check can make a mistake. Set up "+link("#prime","Amazon purchase restrictions")+" before enabling it. If in doubt, keep manual confirmation.",
             "Option expérimentale, désactivée par défaut. La reconnaissance visuelle peut se tromper. Active "+link("#prime","les restrictions d’achat Amazon")+" avant de l’utiliser. En cas de doute, garde la confirmation manuelle."),
        steps(("If Raccord offers a patch update, rebuild and install the Prime copy once. Leave <b>Frame rate matching</b> enabled for that copy.",
               "Si Raccord indique qu’un nouveau patch est disponible, recrée et installe la copie Prime une fois. Laisse <b>Adapter la fréquence d’affichage</b> activé pour cette copie."),
              ("On Raccord’s home screen, choose <b>Prime Video → Auto-resume after switch</b>. Read the warning, choose <b>Enable</b> and reopen the tile with the white Raccord mark. The offer filter is independent.",
               "Sur l’accueil de Raccord, choisis <b>Prime Video → Reprise auto après la bascule</b>. Lis l’avertissement, choisis <b>Activer</b> et rouvre la tuile marquée du logo blanc Raccord. Le filtre des offres est indépendant."),
              ("Wait for the title page to settle. Look for a blue check and <b>Included with Prime</b> or <b>Included with Amazon Prime</b>. Briefly press <b>OK</b> on the white ▶ button above it. On episode pages, keep Resume selected above the ad-free offer. An arrow cancels the retry.",
               "Attends que la fiche soit stable. Repère la coche bleue et la mention <b>Inclus avec Prime</b> ou <b>Inclus avec Amazon Prime</b>. Appuie brièvement sur <b>OK</b> sur le bouton blanc ▶. Sur une fiche d’épisode, reste sur Reprendre, au-dessus de l’offre sans publicité. Une flèche annule la reprise."),
              ("Once the mode is stable, the copy checks the menu again. It can repeat OK once if the same title, button and inclusion label are still visible. If prompted, check the selection and confirm yourself. Switch the option off in the same menu to use manual confirmation again.",
               "Une fois la fréquence stabilisée, la copie vérifie à nouveau la fiche. Elle peut répéter OK une seule fois si le titre, le bouton et la mention d’inclusion sont identiques. Si un message te le demande, vérifie et confirme toi-même. Pour revenir à la confirmation manuelle, désactive l’option au même endroit.")),
        shot("prime-resume", "Choose Enable to try auto-resume. Cancel keeps the second press manual.",
             "Choisis Activer pour essayer la reprise automatique. Annuler conserve le deuxième appui manuel."),
        paragraph("The check runs on the TV, on supported English and French menus only. No image is saved or sent. Raccord cannot verify what your account includes.",
                  "La vérification se fait sur la TV, sur les menus compatibles en français et en anglais. Aucune image n’est conservée ni envoyée. Raccord ne peut pas vérifier les droits de ton compte."),
        paragraph("For extra features, "+link("#patches","choose optional Morphe patches")+" before preparing the copy. You can also add them later.",
                  "Pour ajouter des fonctions, "+link("#patches","choisis des patchs Morphe facultatifs")+" avant de préparer la copie. Tu peux aussi les ajouter plus tard."),
        note("Keep Raccord's data. Removing it also removes the keys needed for "+link("#updates","copy updates")+".",
             "Conserve les données de Raccord. Les effacer supprime aussi les clés nécessaires aux "+link("#updates","mises à jour des copies")+"."))
    upstream = "https://github.com/semicoloncolonel/tv-stream-patches/releases/tag/v1.3.2"
    add("patches", daily, ("Morphe patches", "Patchs Morphe"),
        ("Add a feature to a copy", "Ajouter une fonction à une copie"),
        ("A patch changes part of a player’s code. Try skipping the opening animation on Disney+, for example. Frame rate matching and the Prime offer filter already work without the extra module.",
         "Un patch modifie une partie du code du lecteur. Tu peux par exemple passer l’animation de démarrage de Disney+. L’adaptation de la fréquence et le filtre Prime fonctionnent déjà sans le module supplémentaire."),
        note("Only use authors you trust. Even listing the available options loads code in the module. A patch you install runs inside the player with access to its data and permissions. A signature identifies a key. It cannot tell you whether code is safe.",
             "Choisis des auteurs de confiance. Afficher les options charge déjà du code dans le module. Une fois installé, un patch s’exécute dans le lecteur avec accès à ses données et à ses autorisations. Une signature identifie une clé sans garantir la sécurité du code."),
        h("Install the module once", "Installer le module"),
        steps(("Select <b>Prime Video</b> or <b>Disney+</b> on the home screen. Check that the official player is installed. Open <b>Morphe sources and patches</b>. For Netflix, use the "+link("#install","official app setup")+".",
               "Sur l’accueil, choisis <b>Prime Video</b> ou <b>Disney+</b>. Vérifie que le lecteur officiel est installé. Ouvre <b>Sources et patchs Morphe</b>. Pour Netflix, suis "+link("#install","le parcours de l’application officielle")+"."),
              ("Choose <b>Install patch module</b> or <b>Update patch module</b>. Allow Raccord to install apps if asked. Confirm the download and installation on the TV.",
               "Choisis <b>Installer le module</b> ou <b>Mettre à jour le module</b>. Si Android le demande, autorise Raccord à installer des applications. Confirme le téléchargement et l’installation sur la TV."),
              ("Return to <b>Morphe sources and patches</b>. Look for three source buttons. The module has no separate launcher tile. Its version and signature must match Raccord.",
               "Reviens dans <b>Sources et patchs Morphe</b>. Trois choix de source apparaissent. Le module n’a pas de tuile sur l’accueil. Sa version et sa signature doivent correspondre à celles de Raccord.")),
        shot("patches", "Sources and selections belong to one app. Choosing a Disney+ patch leaves Prime Video unchanged.",
             "Chaque appli garde ses sources et sa sélection. Choisir un patch Disney+ laisse Prime Video intact."),
        h("Pick one source", "Choisir une source"),
        paragraph("<b>TV Stream Patches</b> fetches "+link(upstream,"version 1.3.2 from semicoloncolonel")+". On supported Disney+ versions you can skip the launch video or hide rating requests. Prime Video has an experimental quality setting. Forcing a format your device cannot decode can interrupt playback.",
                  "<b>TV Stream Patches</b> récupère "+link(upstream,"la version 1.3.2 de semicoloncolonel")+". Sur les versions compatibles de Disney+, tu peux passer la vidéo de démarrage ou masquer la demande de note. Sur Prime Video, le réglage de qualité est expérimental. Forcer un format incompatible avec ton appareil peut interrompre la lecture."),
        paragraph("<b>Add from GitHub</b> accepts a public project in the form <code>owner/repository</code>. Its latest stable release needs a single signed <code>.mpp</code> file with a GitHub checksum.",
                  "<b>Ajouter depuis GitHub</b> accepte un projet public au format <code>auteur/dépôt</code>. La dernière version stable doit proposer un seul fichier <code>.mpp</code> signé avec une empreinte de téléchargement fournie par GitHub."),
        paragraph("<b>Import a .mpp file</b> opens the Android file picker. Choose the signed bundle on the TV or a USB drive. If your TV lacks a file picker, try the GitHub option. The limit is 24 MiB per file and four sources per player.",
                  "<b>Importer un fichier .mpp</b> ouvre le sélecteur de fichiers Android. Choisis le fichier signé sur la TV ou sur une clé USB. Si ta TV n’a pas de sélecteur, essaie GitHub. Tu peux enregistrer quatre sources par lecteur, jusqu’à 24 Mio par fichier."),
        h("Check the author and install", "Vérifier l’auteur et installer"),
        steps(("Compare the signing fingerprint with one obtained from the author. For the suggested version it is <code>4c2b a5d2 28d4 532f</code>. If in doubt, cancel. Otherwise choose <b>Trust and list</b>.",
               "Compare l’empreinte de signature à celle communiquée par l’auteur. Pour la version proposée, elle vaut <code>4c2b a5d2 28d4 532f</code>. En cas de doute, annule. Sinon, choisis <b>Accepter et afficher</b>."),
              ("Open a patch, read the description and dependencies, choose <b>Select patch</b> and then <b>Save selection</b>. Check the list on the right. Nothing is selected by default.",
               "Ouvre un patch et lis sa description et ses dépendances. Choisis <b>Sélectionner le patch</b> puis <b>Enregistrer la sélection</b>. Vérifie la liste à droite. Rien n’est coché par défaut."),
              ("Press <b>Back</b> to return to the app page, then create, update or rebuild the copy. Choose <b>Prepare → Install copy</b> and confirm in Android. Launch the tile with the small white Raccord mark.",
               "Appuie sur <b>Retour</b> pour revenir à la fiche de l’appli, puis crée, mets à jour ou recrée la copie. Choisis <b>Préparer → Installer la copie</b> et confirme dans Android. Ouvre la tuile avec la petite signature blanche Raccord.")),
        faq(t("I can’t see a patch", "Mon patch n’apparaît pas"),
            t("Only compatible code patches for this TV package and version are listed. Resource or manifest changes and patches requiring manual options are unsupported. An update from Google Play can change compatibility.",
              "Seuls les patchs de code compatibles avec ce paquet TV et cette version apparaissent. Les modifications de ressources ou du manifeste et les options à régler manuellement ne sont pas prises en charge. Une mise à jour du Play Store peut changer la compatibilité.")),
        faq(t("How do I remove or update a patch?", "Comment retirer ou mettre à jour un patch ?"),
            t("Open <b>Saved sources</b> to change one selection or remove a source. To start over, choose <b>Clear selection</b>. Rebuild and install the copy each time. Removing the module alone leaves installed copies unchanged. To review a newer release, add the GitHub project again or import the new file yourself.",
              "Dans <b>Sources enregistrées</b>, modifie un choix ou supprime une source. Pour tout retirer, utilise <b>Tout désélectionner</b>. Recrée et installe la copie dans les deux cas. Retirer le module seul laisse les copies installées intactes. Pour examiner une nouvelle version, ajoute à nouveau le dépôt GitHub ou importe le nouveau fichier.")))
    add("prime", daily, ("Prime Video", "Prime Video"),
        ("See fewer offers on Prime Video", "Limiter les offres sur Prime Video"),
        ("Use the Prime tab in the official app, or select a channel you subscribe to. In a managed copy, you can also hide recognized offer tiles.",
         "Dans l’application officielle, ouvre l’onglet Prime ou l’icône d’une chaîne à laquelle tu es abonné. Une copie gérée permet aussi de cacher les offres reconnues."),
        shot("prime", "The display filter and Amazon purchase restrictions are separate controls.", "Le filtre visuel et les restrictions d’achat Amazon sont deux réglages distincts."),
        h("Filter the copy", "Filtrer la copie"),
        paragraph("Open <b>Prime Video → Hide extra offers</b>. Build or update the copy if prompted. Reopen it. You can leave frame rate matching off.",
                  "Choisis <b>Prime Video → Masquer les offres payantes</b>. Si nécessaire, crée ou mets à jour la copie. Rouvre-la. L’adaptation de la fréquence peut rester désactivée."),
        paragraph("The filter hides Subscriptions and Store. It looks for yellow shopping bags in rows and search results. It can also hide promotions, the name and date of a paid match in Sports, and the ad-free offer on episode pages when it recognizes them.",
                  "Le filtre masque Abonnements et Boutique. Il repère les sacs jaunes dans les rangées et la recherche. Il peut aussi masquer les promotions, le nom et la date d’un match payant dans Sport et l’offre sans publicité sur les fiches d’épisodes quand il les reconnaît."),
        paragraph("In supported menus, titles move together to fill the gap. If a banner is a recognized offer, the first row takes its place. The filter only changes what you see inside the copy.",
                  "Dans les menus reconnus, les titres se rapprochent pour combler les espaces. Quand Raccord reconnaît un bandeau payant, la première rangée prend sa place. Le filtre modifie uniquement ce que tu vois dans la copie."),
        paragraph("Use the remote’s arrows. While the menu skips a hidden item, Raccord waits for the focus to settle. If you pressed OK during a transition, wait for the highlight to stop moving and press OK once.",
                  "Utilise les flèches de la télécommande. Quand le menu saute une entrée masquée, Raccord attend que la sélection se stabilise. Si tu as appuyé sur OK pendant une transition, attends que la sélection s’arrête puis appuie une fois sur OK."),
        h("Choose the opening page", "Choisir la page de démarrage"),
        steps(("Select <b>Tabs and start page</b>. Press OK on a tab to show or hide it. The filter also hides recognized channel shortcuts after Prime, including free channels. To keep them, turn off the filter and hide just Subscriptions.",
               "Choisis <b>Rubriques et page de démarrage</b>. Appuie sur OK sur une rubrique pour la masquer ou la réafficher. Le filtre masque aussi les raccourcis de chaînes reconnus après Prime, même gratuites. Pour les garder, désactive le filtre et masque uniquement Abonnements."),
              ("Hide <b>Home</b>. Select a visible page, for example <b>Prime</b>. Cancel keeps the old settings. At least one tab must stay visible.",
               "Masque <b>Accueil</b>. Choisis une rubrique visible, par exemple <b>Prime</b>. Annuler conserve le réglage précédent. Au moins une rubrique doit rester visible."),
              ("Reopen the copy. On recognized menus the arrows skip hidden tabs. Choose <b>Restore all tabs</b> to undo manual changes. The filter keeps hiding Subscriptions and Store until you turn it off.",
               "Rouvre la copie. Dans les menus reconnus, les flèches sautent les rubriques masquées. <b>Réafficher les rubriques</b> annule tes choix manuels. Le filtre continue de masquer Abonnements et Boutique tant qu’il est actif.")),
        shot("tabs", "Example with Prime as the start page and Sports hidden.", "Exemple avec Prime au démarrage et Sport masqué."),
        note("It cannot read your subscription. It can miss paid offers and hide titles you own. Purchases, rentals and new subscriptions remain possible.",
             "Le filtre ignore tes abonnements. Il peut laisser passer des offres et cacher des titres inclus. Achats, locations et nouvelles souscriptions restent possibles."),
        h("Protect purchases", "Protéger les achats"),
        steps(("Choose <b>Set up the Amazon PIN</b> or visit "+link(PIN,"Amazon parental controls")+". Sign in as the account owner.",
               "Choisis <b>Configurer le code PIN Amazon</b> ou ouvre "+link(PIN,"le contrôle parental Amazon")+". Connecte-toi avec le compte du titulaire."),
              ("Set a private PIN and enable purchase restrictions. Check each device before sharing it. Raccord cannot see your PIN or confirm the setting.",
               "Définis un code privé et active les restrictions d’achat. Vérifie chaque appareil avant de le confier à quelqu’un. Raccord ne voit ni ton code ni l’état de cette protection.")))
    add("updates", daily, ("Updates", "Mises à jour"),
        ("Update Raccord or a player", "Mettre à jour Raccord ou un lecteur"),
        ("The button at the top of the home screen updates Raccord. Each player has its own update alerts.",
         "Le bouton en haut de l’accueil concerne Raccord. Chaque copie a ses propres alertes de mise à jour."),
        shot("settings", "This TV is offline. Reconnect before using Check now.", "Cette TV est hors ligne. Reconnecte-la avant de choisir Vérifier maintenant."),
        h("Raccord", "Raccord"),
        paragraph("Choose <b>Update</b> or <b>Settings and updates → Check now</b>. Read the changes, allow installation if prompted, then confirm in Android. Reopen Raccord. Checks run on launch with an hourly limit and about every six hours when Android allows it.",
                  "Sélectionne <b>Mettre à jour</b> ou <b>Réglages et mises à jour → Vérifier maintenant</b>. Lis les changements, autorise l’installation si besoin puis confirme dans Android. Rouvre Raccord. La vérification se fait au lancement, au plus une fois par heure, puis environ toutes les six heures si Android le permet."),
        paragraph("On older versions, install "+link(DOWNLOAD+"raccord.apk","the latest APK")+" over your current one or rerun the installer. Your preferences and local keys stay in place.",
                  "Avec une ancienne version, installe "+link(DOWNLOAD+"raccord.apk","le dernier APK")+" par-dessus l’existant ou relance l’assistant. Tu conserves tes préférences et tes clés locales."),
        h("Morphe patches", "Patchs Morphe"),
        paragraph("After updating Raccord, open the player’s page. If <b>Update patch module</b> appears, select it. Confirm the download and Android installation, then press Back. Your "+link("#patches", "saved patches")+" remain selected. Only replacing a source requires a new selection for that source.",
                  "Après une mise à jour de Raccord, ouvre la fiche du lecteur. Si <b>Mettre à jour le module</b> apparaît, choisis cette option. Confirme le téléchargement et l’installation dans Android, puis appuie sur Retour. Tes "+link("#patches", "patchs enregistrés")+" restent sélectionnés. Si tu remplaces une source, choisis à nouveau ses patchs."),
        h("Player copies", "Copies des lecteurs"),
        paragraph("Choose the player, open <b>Manage copy and updates</b> and enable <b>Update alerts for this copy</b>. When Google Play updates the original, select <b>Update copy → Prepare → Install copy</b>. Raccord compares the installed versions locally. Android may delay or hide notifications.",
                  "Choisis l’appli, puis <b>Gérer la copie et ses mises à jour</b>. Active <b>Alertes de mise à jour de la copie</b>. Quand Google Play a mis à jour l’original, sélectionne <b>Mettre à jour la copie → Préparer → Installer la copie</b>. Raccord compare les versions installées sur la TV. Android peut retarder ou masquer une alerte."),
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
            t("Wake the TV and accept the connection you just started. After pairing, use the connection port. Press R and Enter to refresh the list or Enter on an empty line to cancel.",
              "Réveille la TV et accepte la connexion que tu viens de lancer. Après l’association, utilise le port de connexion. Tape R puis Entrée pour actualiser la liste ou valide une ligne vide pour annuler.")),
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
        paragraph("Finish any installs. Restart the "+link("#install","installer")+". Choose action <b>4</b> immediately after choosing your language. Reconnect the TV, check the device and confirm. Turn debugging off afterwards.",
                  "Termine les installations. Relance "+link("#install","l’assistant")+". Choisis l’action <b>4</b> juste après le choix de la langue. Reconnecte la TV, vérifie l’appareil et confirme. Désactive ensuite le débogage."),
        h("Network and storage", "Réseau et stockage"),
        paragraph("Raccord contacts GitHub for updates and when you ask for a module or patch download. Timing, settings and copy keys stay on your TV. You can disable automatic checks in Settings and updates. Players and their copies have their own network access.",
                  "Raccord contacte GitHub pour les mises à jour et quand tu demandes le téléchargement du module ou d’un patch. Les mesures, préférences et clés restent sur la TV. Tu peux désactiver la recherche automatique dans Réglages et mises à jour. Les lecteurs et leurs copies gardent leur accès réseau."),
        note("To uninstall, remove unwanted copies, the optional Raccord · Patch module and then Raccord from Android settings. Removing Raccord or clearing its storage deletes the keys for updating local copies. Originals stay installed.",
             "Pour désinstaller, enlève les copies inutiles puis le module facultatif Raccord · Patch module et enfin Raccord depuis les paramètres Android. Supprimer Raccord ou effacer son stockage détruit les clés de mise à jour des copies. Les originaux restent installés."))

    modes = [
        ("judder", "Judder", "Judder", "24 → 60 Hz"),
        ("micro", "Micro-stutters", "Micro-saccades", t("23.976 → 24 Hz", "23,976 → 24 Hz")),
        ("pacing", "Uneven frame pacing", "Cadence irrégulière", "25 → 60 Hz"),
        ("control", "Already matched", "Déjà adapté", "30 → 60 Hz")
    ]
    selectors = ''.join(f'<button value="{key}"><strong>{t(en, fr)}</strong><span>{rate}</span></button>'
                        for key, en, fr, rate in modes)
    def track(key, en, fr):
        return f'''<section class="track {key}">
<div class="readout"><b>{t(en, fr)} <span data-hz></span></b><span data-reading></span></div>
<div class="panorama"><canvas role="img" aria-label="{t(en,fr)}"></canvas></div>
<div class="tape" aria-hidden="true"></div></section>'''
    demo = f'''<section id="timing">
<div class="scenes" data-scene role="group" aria-label="{t("Example","Exemple")}">{selectors}</div>
<div class="playback">
<button id="run" aria-pressed="false">{icon("play")}<span>{t("Play","Lire")}</span></button>
<button id="step">{t("Step","Un pas")}{icon("right")}</button>
<div class="switches" data-speed><button value="slow">{t("Slow","Ralenti")} ×⅛</button>
<button value="real">{t("Real time","Temps réel")}</button></div>
</div>
{track("fixed","Fixed","Fixe")}
{track("matched","Matched","Adapté")}
<div class="scrub"><input id="scrub" type="range" min="0" max="10000" value="0" step="1" aria-label="{t("Time in the example","Position dans l’exemple")}">
<span id="clock"></span></div>
<div class="replay"><span id="window"></span><button id="event">{t("Show the hitch","Voir l’accroc")}</button></div>
<p id="explain" aria-live="polite"></p>
<noscript>{t("Enable JavaScript for the moving comparison. The timings are explained below.", "Active JavaScript pour voir la comparaison animée. Les durées sont expliquées ci-dessous.")}</noscript>
</section>'''
    add("demo", first, ("Timing demo", "Démonstration"),
        ("See the difference in motion", "Voir la différence en mouvement"),
        ("Watch the train windows cross the centre line. Both views show the same film at the same instant. Press Play, then pause or step to the next change in either view.",
         "Regarde les fenêtres du train franchir le repère central. Les deux vues montrent le même film au même instant. Lance la lecture, puis avance d’un pas pour voir le prochain changement sur l’une ou l’autre ligne."),
        demo,
        h("How to read the two strips", "Comment lire les deux bandes ?"),
        paragraph("Each block is one source frame. Its width is the time the frame stays visible. The vertical line below each scene marks the same instant. A long block makes a moving object hang. A short one hurries it along.",
                  "Chaque bloc représente une image de la vidéo. Sa largeur donne sa durée à l’écran. Le trait sur les deux bandes indique le même instant. Un bloc long retient le mouvement. Un bloc court l’accélère."),
        paragraph("<b>Judder.</b> At 24 fps and 60 Hz, a pan takes a long step, then a short one. Three refreshes last 50 ms, two last 33.3 ms. At 24 Hz each frame lasts 41.7 ms.",
                  "<b>Judder.</b> À 24 i/s sur un écran à 60 Hz, le panoramique avance par à-coups réguliers. Trois balayages durent 50 ms, deux en durent 33,3. À 24 Hz, chaque image dure 41,7 ms."),
        paragraph("<b>Micro-stutters.</b> 23.976 fps is short for 24,000 / 1,001. At 24 Hz, a player keeping the source clock may hold a frame for 83.3 ms about every 41.7 seconds. Some players adjust playback speed instead.",
                  "<b>Micro-saccades (micro-stutters).</b> 23,976 i/s désigne 24 000 / 1 001. À 24 Hz, un lecteur qui respecte cette horloge peut retenir une image pendant 83,3 ms environ toutes les 41,7 secondes. Certains lecteurs ajustent la vitesse de lecture."),
        paragraph("<b>Uneven frame pacing.</b> Frame durations can vary in other patterns too. At 25 fps on 60 Hz, five frames share twelve refreshes. At 50 Hz each lasts exactly 40 ms. Judder is one visible result of uneven pacing.",
                  "<b>Cadence irrégulière (uneven frame pacing).</b> Les durées peuvent aussi varier selon d’autres motifs. À 25 i/s sur 60 Hz, cinq images se partagent douze balayages. À 50 Hz, chacune dure 40 ms. Le judder est un effet visible de cette irrégularité."),
        note("Simulation only. Your browser adds its own timing. This page cannot measure or change HDMI. Raccord requests a mode the TV already supports. Natural film motion, network stalls, missed decoding deadlines and camera shake remain.",
             "Simulation. Le navigateur ajoute son propre rythme. Cette page ne mesure ni ne change le signal HDMI. Raccord demande une fréquence que la TV sait afficher. Le mouvement d’origine du film, les soucis de réseau, les retards de décodage et les secousses de caméra restent visibles."),
        paragraph(link("#match","Check the signal on your TV")+" · "+link("#install","Set up matching")+" · "+link("https://developer.android.com/media/optimize/performance/frame-rate","Frame rate on Android"),
                  link("#match","Vérifier sur ta TV")+" · "+link("#install","Configurer l’adaptation")+" · "+link("https://developer.android.com/media/optimize/performance/frame-rate","La cadence sur Android")))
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
<script defer src="../motion.js"></script>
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
