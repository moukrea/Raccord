# Bien démarrer avec Raccord 0.5.0

**[Voir le guide pas à pas](Demarrer.html)** · **[Essais et limites](VERIFICATION.md)** · **[Compiler depuis les sources](README.md)**

Raccord fonctionne à partir d’Android TV 8. Elle recherche une fréquence compatible avec la vidéo en cours, à la résolution de l’écran. Aucun nombre d’images par seconde à régler soi-même. La TV, le boîtier et éventuellement l’ampli doivent accepter la fréquence.

![Accueil de Raccord](docs/raccord.png)

## Quel parcours choisir ?

| Ton objectif | Depuis l’accueil | Configuration |
| --- | --- | --- |
| Suivre Prime Video, Netflix et Disney+ officiels | **Configurer l’adaptation automatique** | ADB une fois, avec l’assistant |
| Vérifier la détection sans changer de fréquence | **Observer sans changer l’écran** | ADB pour les diagnostics uniquement |
| Adapter la lecture sans ADB | **Copies patchées** | Prime Video ou Disney+, installation locale et confirmation Android |
| Masquer les offres avec panier jaune | **Prime Video · Catalogue et achats** | Copie Prime Video créée par Raccord, filtre facultatif |
| Demander un code avant les achats et nouvelles souscriptions | **Prime Video · Catalogue et achats → Configurer le code PIN Amazon** | Compte Amazon, sans copie ni ADB |

Commence par le suivi officiel si tu peux utiliser ADB une fois. Le lecteur garde ses mises à jour et sa signature. Pour Netflix, c’est le seul mode proposé. L’observation dépend des données qu’Android expose, y compris pendant la lecture de contenu protégé. Le gestionnaire n’exige aucun service d’accessibilité.

## Installation et mise à jour

- Télécharge le [pack de la dernière version](https://github.com/moukrea/Raccord/releases/latest/download/raccord.zip) puis décompresse `raccord.zip`. Ouvre `Demarrer.html` sur l’ordinateur. L’assistant ADB peut installer Raccord pendant la configuration.
- Sans ADB, transfère `raccord.apk` sur une clé USB ou par ta méthode habituelle. Ouvre-le sur la TV depuis un gestionnaire de fichiers. Vérifie sa provenance et n’autorise cette source que le temps de l’installation.
- Pour mettre à jour Raccord, Cadence TV 0.3.0 ou Épure TV 0.4.0, installe le [dernier APK](https://github.com/moukrea/Raccord/releases/latest/download/raccord.apk) par-dessus l’ancienne version signée par la même clé. Le nom sur l’accueil change. Le paquet `dev.cadence.companion`, les préférences et l’espace de clés locales sont conservés. Une ancienne copie peut indiquer **Patch à refaire**. Recrée-la une fois depuis la TV.
- Une ancienne copie Netflix ne reçoit plus de mises à jour dans cette édition. Elle n’est pas supprimée automatiquement. Utilise l’original. Si tu retires l’ancienne copie depuis Android, vérifie son identifiant `dev.cadence.alt.netflix`.


## Suivi automatique avec ADB

Prévois un ordinateur et un câble USB de données si ta TV le permet, ou ton réseau local privé. Sur la TV, choisis **Configurer l’adaptation automatique**. **Guide ADB et autorisations** rouvre le guide à tout moment. Les deux indicateurs affichent les autorisations détectées par Raccord.

![Étape du guide ADB avec les commandes et les indicateurs](docs/guide-adb.png)

1. Télécharge les [Android SDK Platform-Tools de Google](https://developer.android.com/tools/releases/platform-tools). Décompresse-les. Place le dossier `platform-tools` à côté de `setup-tv.sh` et de `setup-tv.ps1` dans le pack. Si `adb` est déjà dans le PATH, le dossier est facultatif.
2. Sur Android TV, ouvre **Paramètres → Système** ou **Préférences de l’appareil → À propos**. Appuie sept fois sur **Build** ou **Numéro de build**. Reviens aux **Options pour les développeurs**. Active le débogage USB ou réseau selon les options proposées. N’ouvre aucun port sur ton routeur.
3. Dans un terminal ouvert dans le dossier du pack, lance le guide adapté à ton ordinateur.

**Windows PowerShell**

```powershell
.\setup-tv.ps1
```

**macOS ou Linux**

```bash
bash setup-tv.sh --guide
```

4. Pour une TV en USB, laisse les deux adresses vides. En réseau, saisis uniquement l’adresse affichée par la TV. Si elle propose un code d’association, utilise le port d’association pour la première étape et le port de connexion pour la seconde. Certains appareils affichent une seule adresse avec le port 5555. Utilise-la uniquement si la TV l’indique.
5. Contrôle l’empreinte et accepte uniquement la demande de ton ordinateur sur la TV. Saisis l’identifiant complet de la bonne ligne marquée `device`. S’il manque ou si l’état est `unauthorized`, valide la connexion sur la TV et relance le guide. Le script ne sélectionne aucun appareil de lui-même.
6. Sur la TV, sélectionne **Adapter automatiquement** ou **Activer l’adaptation**. Choisis chaque lecteur à droite de l’accueil pour ouvrir l’original ou changer son suivi. Un point plein indique un lecteur sélectionné. **Relancer au démarrage** permet de redémarrer le suivi après un redémarrage du boîtier si le service était actif. Coupe ensuite le débogage USB ou réseau.

L’ordinateur peut être éteint. La mesure se fait sur la TV. Un changement HDMI peut produire une courte coupure au début et à la fin de la vidéo.

### Commandes directes

Si le système bloque l’exécution des scripts, utilise [ADB](https://developer.android.com/tools/adb) directement. Sous Windows PowerShell, remplace `adb` par `.\adb.exe` depuis le dossier des outils si nécessaire. Sur macOS ou Linux, utilise `./adb` depuis ce dossier. Le chemin de l’APK doit alors pointer vers le pack.

```sh
adb devices
adb -s ID install -r raccord.apk
adb -s ID shell pm grant dev.cadence.companion android.permission.DUMP
adb -s ID shell appops set dev.cadence.companion SYSTEM_ALERT_WINDOW allow
```

Remplace `ID` par l’identifiant ADB complet. Pour le réseau, connecte-toi au préalable avec `adb connect IP:PORT`, précédé de `adb pair IP:PORT_ASSOCIATION` si la TV demande un code. Les ports peuvent différer. L’étape `install` est facultative si cette version est déjà installée. Les commandes directes visent le profil Android principal. Les scripts déterminent le profil actif.

| Action | Bash | PowerShell |
| --- | --- | --- |
| Installer sans accorder d’accès | `bash setup-tv.sh ID --install` | `.\setup-tv.ps1 -Serial ID -Mode install` |
| Observer uniquement | `bash setup-tv.sh ID --observe` | `.\setup-tv.ps1 -Serial ID -Mode observe` |
| Adapter automatiquement | `bash setup-tv.sh ID --auto` | `.\setup-tv.ps1 -Serial ID -Mode auto` |
| Arrêter et retirer les deux accès | `bash setup-tv.sh ID --revoke` | `.\setup-tv.ps1 -Serial ID -Mode revoke` |

Le mode observation laisse la fréquence inchangée. Il ne retire pas un accès de superposition accordé précédemment. Pour le retirer, utilise la révocation puis reconfigure l’observation.

### Ce que permettent les autorisations

- [DUMP](https://developer.android.com/reference/android/Manifest.permission#DUMP) est un accès étendu aux diagnostics système. Raccord appelle localement `dumpsys SurfaceFlinger --list` et `--latency`, pour identifier les surfaces vidéo des lecteurs suivis et lire leurs horodatages. Quand Prime anime à la fois son menu et une vidéo, elle peut aussi lire les dimensions et positions de ces deux surfaces dans le diagnostic complet de `SurfaceFlinger`. Les autres lignes sont ignorées. Aucune sortie brute ni aucun nom de fenêtre n’est enregistré sur disque.
- La superposition sert à présenter à Android une demande de mode d’écran au moyen d’une fenêtre de 1 pixel. Cette fenêtre ne prend ni le focus ni les touches.
- Le service de premier plan indique quand le suivi est actif. Les autorisations d’installation et de notification concernent le parcours des copies. Raccord ne demande aucun accès Internet, microphone, caméra, capture d’écran ou lecture des données des comptes.
- Le bouton **Arrêter l’adaptation** arrête le suivi. Pour retirer également les accès ADB, utilise la ligne de révocation du tableau. La révocation force l’arrêt de Raccord. Fais-la hors d’une préparation ou d’une installation de copie. Rouvre Raccord pour reprendre les alertes éventuelles.

### Pourquoi l’accessibilité ne suffit pas

Les [événements d’accessibilité Android](https://developer.android.com/reference/android/view/accessibility/AccessibilityEvent) signalent par exemple un changement de fenêtre ou de sélection. Ils ne donnent pas la date de présentation de chaque image du film. Pour distinguer 23,976 de 24 i/s, Raccord utilise les horodatages que le système d’affichage rend disponibles avec DUMP. Le suivi continue ensuite dans un service de premier plan démarré depuis l’application.

Une copie peut recevoir directement les [dates de présentation du décodeur](https://developer.android.com/reference/android/media/MediaCodec.BufferInfo#presentationTimeUs) quand le lecteur les expose. C’est pourquoi elle peut fonctionner sans accès ADB. Pour Netflix, l’identité du signataire a changé lors de l’essai sur la version 11.0.1 et le lecteur s’est arrêté, même avec le code intact. Raccord propose donc uniquement le suivi du lecteur Netflix officiel.

## Prime Video et les achats en supplément

### Voir les titres inclus

L’application officielle propose l’onglet **Prime** et les icônes de tes abonnements. Commence par cet onglet pour voir ce que couvre Prime. Une chaîne souscrite séparément possède sa propre sélection. Amazon [explique les onglets et le panier jaune](https://www.aboutamazon.fr/actualites/actualites/prime-video-experience-streaming-nouveautes).

### Masquer les offres reconnues dans la copie

![Filtre expérimental de la copie Prime](docs/catalogue.png)

1. Ouvre **Prime Video · Catalogue et achats → Masquer les suppléments**. Lis les limites et choisis **Activer**.
2. Choisis **Créer la copie Prime Video** ou **Actualiser le patch**, puis suis le parcours de création ci-dessous. Si elle est déjà compatible, choisis directement **Ouvrir la copie**.
3. Quand le menu présente une vignette avec le panier jaune reconnu, elle est recouverte d’un cartouche **Offre masquée**. Passe au titre suivant avec les flèches. Si la sélection est elle aussi reconnue, OK est ignoré sur cette tuile. Retour reste disponible.
4. Le filtre et l’adaptation sont indépendants. Pour utiliser uniquement le filtre, choisis **Copies patchées → Prime Video → Adaptation de la copie · Désactivée**. Après un changement, retourne dans la copie. Il n’est pas nécessaire de la reconstruire.

Ce filtre visuel est expérimental. Il ne consulte pas les droits de ton compte et ne retire pas les offres du catalogue Amazon. Le menu garde son ordre. Des promotions, essais, abonnements, fiches, boutons et autres formats peuvent rester visibles. Le masquage suit l’affichage du menu et peut avoir un délai. Un titre inclus peut aussi être masqué. En mode invité, une offre nécessitant simplement Prime peut porter un panier jaune. Le filtre ne constitue pas un contrôle parental.

La copie échantillonne uniquement sa surface de menu Ignite prise en charge, au premier plan sur un écran 16/9. Elle s’abstient en présence d’un lecteur en plein écran ou d’une fenêtre sécurisée. Un aperçu dans une petite vignette possède sa propre surface vidéo et reste exclu de l’analyse. L’extension efface les pixels de travail en mémoire après chaque analyse. Elle ne les enregistre pas sur disque et ne les transmet pas. La copie garde les accès réseau du lecteur d’origine, alors que le gestionnaire Raccord ne demande aucun accès Internet.

### Exiger un code avant une dépense

![Restrictions d’achat Amazon et accès depuis le téléphone](docs/achats.png)

1. Choisis **Configurer le code PIN Amazon**. Ouvre la [page de contrôle parental de Prime Video](https://www.primevideo.com/settings/parental-controls) sur la TV ou scanne le QR code si le navigateur n’est pas disponible.
2. Avec le compte titulaire, définis un code PIN de compte et garde-le secret.
3. **Active aussi les restrictions d’achat.** La création du code seule ne les active pas. Vérifie le réglage pour les appareils de la famille avant de leur confier la télécommande. Sur Fire TV, configure aussi les restrictions sur l’appareil.

Cette protection relève d’Amazon. Elle concerne les achats et les nouvelles souscriptions sur Prime Video. Raccord ne reçoit ni ton code ni une confirmation de l’état du compte. Consulte [le contrôle parental](https://www.primevideo.com/-/fr/help?csTools=510&nodeId=G26NRYUT8ATMMZRB) et [l’activation des restrictions](https://www.primevideo.com/-/fr/help/?language=fr&nodeId=GLXEVNQYW2WHZ6JP).

## Créer une copie sur la TV

![Gestion des copies depuis la télécommande](docs/copies.png)

1. Installe l’application officielle **Prime Video** ou **Disney+** pour Android TV depuis le Play Store. Laisse l’original installé. Le gestionnaire vérifie l’identité de l’éditeur pour les applications et versions qu’il connaît.
2. Dans **Copies patchées**, choisis le lecteur puis **Créer la copie → Préparer**. Raccord lit les fichiers de l’installation, ajoute l’extension et signe localement chaque APK. Garde assez d’espace libre pour la préparation et la copie. La préparation se fait sans ordinateur.
3. Choisis **Autoriser l’installation** si ce bouton apparaît. Autorise Raccord dans Android, reviens au gestionnaire, sélectionne **Installer la copie** et valide dans Android. Si la TV a fermé le gestionnaire pendant le passage dans les réglages, rouvre **Copies patchées**. Une préparation valide reste récupérable pendant 30 minutes.
4. Choisis **Ouvrir la copie**. Le nom reste identique, la bannière du lanceur porte Raccord. Les deux installations ont des identifiants, signatures et données distincts. Aucune session de l’original n’est copiée.
5. Pour ne plus l’utiliser, reprends l’original. Tu peux enlever la copie dans les paramètres Android. Les deux identifiants réservés aux copies sont `dev.cadence.alt.prime` et `dev.cadence.alt.disney`. Tu peux retirer l’autorisation d’installation entre deux mises à jour.

Un éditeur peut refuser la connexion ou la lecture sur une copie. Conserve l’original. Une signature inconnue, un retour à une version antérieure ou une application incompatible peuvent empêcher la préparation. **Ne désinstalle pas Raccord et n’efface pas ses données** si tu veux conserver la clé de mise à jour de la copie. La clé privée propre à chaque lecteur reste dans Android Keystore.

### Après une mise à jour du Play Store

![Comparaison des versions sur des lecteurs de test](docs/mise-a-jour.png)

Dans **Copies patchées**, active **Activer les alertes** et accepte la demande de notification éventuelle. Raccord compare la version de l’original **déjà installé** à celle de la copie locale. Elle ne consulte pas le catalogue du Play Store. La vérification s’effectue à l’ouverture, sur certains changements d’installation et périodiquement si les alertes sont activées. Android peut la retarder ou masquer une notification. L’écran des copies indique aussi les écarts.

Après la mise à jour de l’original, ouvre l’alerte ou **Copies patchées**. Sélectionne **Mettre à jour la copie → Préparer → Installer la copie**, puis confirme dans Android. La signature locale est réutilisée. Aucune installation silencieuse.

## Vérifier le résultat

[Exemple de diagnostic après un aperçu sur Prime Video officiel](docs/observation.png)

1. Lance un programme d’au moins une minute. Laisse passer le générique ou les animations. En suivi officiel, rouvre ensuite Raccord pour lire le dernier diagnostic. **Horodatages demandés** indique une cadence déduite des dates de présentation. **Estimation** signale un calcul à partir des cycles de l’écran. **Petit aperçu du menu** signifie que l’adaptation a été écartée. Les copies font leur demande dans leur propre fenêtre.
2. Consulte les informations du téléviseur ou de l’ampli **pendant la vidéo**. À 25 i/s, 50 Hz convient. À 23,976 i/s, un écran à 23,976 ou 119,88 Hz convient. Un mode à 24,000 Hz n’est pas interchangeable avec 23,976 Hz.
3. Arrête la lecture. Raccord retire sa demande de mode. Le système peut ensuite revenir à la fréquence du menu. Si la fréquence est déjà compatible, aucune bascule n’est nécessaire.

En l’absence d’horodatage fiable ou d’un mode compatible à la même résolution, le suivi laisse la fréquence inchangée. Un affichage à fréquence unique, les restrictions du constructeur, un décodeur matériel ou un tunnel vidéo peuvent limiter le résultat. Android peut aussi ignorer une demande. La [documentation Android](https://developer.android.com/media/optimize/performance/frame-rate) précise comment le système choisit la fréquence.

Pour arrêter le suivi, sélectionne **Arrêter l’adaptation** ou **Arrêter l’observation**. L’arrêt du service n’affecte pas les copies. Le mode **Relancer au démarrage** est facultatif. Il ne peut pas empêcher un fabricant de suspendre l’application.

## Variante pour ordinateur

Le fichier `raccord.mpp` est un bundle Morphe indépendant, inutile pour l’installation depuis la TV. L’empreinte publique de cette édition est `ac4e 6ff9 9788 3c04`. Le patch **Match video frame rate** cible Prime Video et Disney+ pour Android TV. Le patch optionnel **Hide paid Prime Video offers** ajoute le filtre à Prime Video. Les réglages de cette variante sont fixés à la création. Une édition préparée sur ordinateur doit être actualisée avec la clé de cet ordinateur, jamais avec celle de Raccord sur la TV.

Voir [les commandes de compilation et de préparation](README.md) et [les vérifications réalisées](VERIFICATION.md).
