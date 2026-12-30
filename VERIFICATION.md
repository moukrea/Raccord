# Vérifications de Raccord

## Android TV 14

La [suite de lecture sur Android TV 14](https://github.com/moukrea/Raccord/actions/runs/52739395856/job/163230186394) a reconnu 23,976, 24 et 25 i/s sur les trois lecteurs de laboratoire sans patch. Les sept lectures après traitement par Morphe, les demandes de mode simulées et le filtre sur le menu de test ont réussi. L’APK public 0.5.0 a également été installé localement sur la version 0.4.0 dans une TV virtuelle Android 14, en conservant la date de première installation.

Sur cette image, SurfaceFlinger peut lister un conteneur et une couche de rendu BLAST pour la même surface vidéo. Le [code de SurfaceView dans Android 14](https://github.com/aosp-mirror/platform_frameworks_base/blob/android-14.0.0_r1/core/java/android/view/SurfaceView.java#L1204-L1222) montre la création de ces deux couches. Les tests de Raccord vérifient que le menu Prime seul reste identifiable et que le lecteur est conservé quand il apparaît à côté du menu. Les noms ambigus restent séparés.

## Première version publique 0.5.0

- Sur une image Android TV 11 x86 jetable, l’APK 0.4.0 a été installé et ouvert, puis mis à jour vers Raccord 0.5.0. Le code Android est passé de 4 à 5. L’empreinte du certificat et la date de première installation sont restées identiques. L’activité principale et la première page du guide ADB ont démarré.
- Le constructeur de copies emploie la bibliothèque smali-dexlib2 3.0.10 de Google. Les versions 700 et 701 du lecteur de laboratoire conservent la même clé et les 16 appels vidéo attendus. Les six cas de refus sont couverts.
- Sur la TV virtuelle, Raccord a créé une copie du lecteur de test en version 700. Après la mise à jour de l’original, la notification est apparue et l’installateur Android a accepté la version 701 de la copie en conservant la date de première installation.
- Dans le [test Android TV 11 de la CI](https://github.com/moukrea/Raccord/actions/runs/52731035823/job/163202140608), l’observateur a mesuré successivement 23,976, 24 et 25 i/s sur les trois lecteurs synthétiques sans patch. Les sept lectures sur les lecteurs de laboratoire patchés ont également réussi, y compris à 29,97, 50 et 59,94 i/s. L’écran de l’émulateur ne proposait que 60 Hz. Les autres modes d’écran ont été simulés dans des tests séparés.
- Un contrôle local hors ligne a traité les deux archives commerciales référencées en fin de page, avec l’extension de la version 0.5.0. Les vingt APK de chaque archive ont conservé leurs bibliothèques natives à l’identique. La vérification a retrouvé 63 appels vidéo instrumentés dans les quatre DEX de Prime Video et 31 dans les quatorze DEX de Disney+. Cet essai ne vérifie ni la connexion ni la lecture.
- Les [journaux de la CI et des releases](https://github.com/moukrea/Raccord/actions) indiquent les tests réalisés pour chaque révision. La CI crée ses propres lecteurs de test. Elle ne contient aucun lecteur commercial, aucune session utilisateur et aucun film issu d’une plateforme.
- La sortie HDMI réelle et les programmes sous abonnement restent à confirmer sur du matériel physique.

## Historique des tests avant publication

La suite du rapport documente la version locale 0.4.0, alors nommée Épure TV. Les captures historiques peuvent afficher cet ancien nom. Ces essais ne sont pas répétés sur les applications commerciales à chaque publication.

**État de validation** · Gestionnaire Android `0.4.0` (4) et bundle Morphe `1.1.0`. Essais sur deux appareils virtuels jetables Android 11, sans compte utilisateur et sans connexion à une TV physique. Les profils, le réseau et la charge du système de test diffèrent d’une TV de salon.

## Ce qui a fonctionné sur les applications commerciales

| Application | Observation de l’original sans patch | Copie locale créée par le gestionnaire |
| --- | --- | --- |
| Prime Video pour Android TV | Trois estimations successives de 25 i/s pendant des aperçus du catalogue invité, avec retour à l’état inactif. | Ouverture en ligne et navigation sans compte. Horodatages de sortie du décodeur à 23,976 et 25 i/s sur des aperçus. Masquage visible dans le menu. |
| Netflix TV | Prise en charge du paquet officiel. Aucun flux Netflix testé. | Aucune option de copie dans le gestionnaire, le moteur ou le bundle. |
| Disney+ | Aucun flux Disney+ testé. | Installation et lancement jusqu’à l’écran de confidentialité, également atteint avec l’original. |

Les aperçus sont les vidéos promotionnelles que Prime lance de lui-même dans son catalogue public. Ils ne valident ni la lecture d’un film sous abonnement ni le fonctionnement avec un flux protégé. L’écran virtuel ne propose que 60 Hz. La sélection des modes HDMI reste à vérifier sur un téléviseur réel.

### Applications officielles

Sur l’émulateur Google APIs x86 avec [traduction ARM](https://android-developers.googleblog.com/2020/03/run-arm-apps-on-android-emulator.html), le service a été lancé depuis **Observer sans changer l’écran** après attribution de `DUMP`. Les données de la couche vidéo de Prime continuaient d’évoluer alors que la couche du menu était immobile. À trois reprises, le service a annoncé `Prime Video 25.0 fps estimated` puis `Released mode`. L’APK final a reproduit la mesure de 25 i/s sur un aperçu en plein écran puis libéré sa préférence. Au retour dans Raccord, la valeur restait visible avec la mention « Estimation ». Cette valeur provient de l’affichage. Elle ne constitue pas un accès aux horodatages du décodeur de l’application officielle.

L’un de ces aperçus était plus petit que l’écran. La version finale tient compte de cette situation en comparant les rectangles de deux couches Ignite quand le diagnostic Android permet de les distinguer. Les tests incluent des aperçus de 896 × 407 et 682 × 384 dans un écran 1 280 × 720, une vidéo plein écran avec bandes noires, les noms ambigus et les diagnostics incomplets. Un nouvel essai du gestionnaire livré sur l’original a identifié la fenêtre de 896 × 407 et inscrit `Prime Video small preview 25.0 fps ignored` sans demander de changement de mode. Une petite résolution de décodage ne suffit pas à identifier un aperçu. Une bande-annonce plein écran peut encore déclencher l’adaptation.

![Écran de diagnostic après un aperçu sur Prime Video officiel](docs/observation.png)

### Copies gérées sur la TV

| Version testée | Code | APK signés | DEX dans la base | Appels vidéo instrumentés | Bibliothèques natives inchangées |
| --- | ---: | ---: | ---: | ---: | ---: |
| Prime Video 6.24.15+v16.0.1.422-allAbis | 606024150 | 20 | 4 | 63 | 6 |
| Disney+ 26.23.1+rc1-2026.12.17 | 1797547030 | 20 | 14 | 31 | 5 |

Les deux applications contiennent des bibliothèques `armeabi-v7a`. La préparation, la signature dans Android Keystore et la confirmation de l’installation sont exécutées sur l’appareil virtuel. Chaque copie dispose de son propre certificat et de son propre paquet. Chaque original signé par l’éditeur reste installé. L’audit après installation vérifie les noms affichés, les versions, les permissions, les autorités de fournisseurs, les marqueurs de configuration, les signatures et les appels ajoutés. L’extension des deux copies est identique octet pour octet à celle du gestionnaire. Un nombre d’appels vérifié ne garantit pas que le service les utilise pour chaque vidéo.

Le gestionnaire a été mis à jour depuis Cadence TV 0.3.0 sans désinstallation. Le paquet reste `dev.cadence.companion`. La copie Prime a aussi été recréée et mise à jour à version identique en conservant la date de première installation et la clé. Un appel de réglage lancé depuis le compte shell de l’émulateur n’a renvoyé aucune valeur. Les deux copies signées par le gestionnaire reçoivent leurs réglages à la reprise de leur activité.

Lors d’un premier essai, la copie Disney+ restait sur son écran de chargement. Le processus audio de l’émulateur s’est arrêté et le système Android a redémarré pendant la comparaison. Après stabilisation, l’original et la copie ont tous deux affiché les choix de confidentialité après 45 secondes. La comparaison visuelle hors barre système retrouve le même écran. Aucun consentement n’a été validé.

### Filtre Prime

- En mode invité, le menu d’Ignite est dessiné dans une seule surface. L’arbre d’accessibilité de cet écran n’expose pas les offres sous forme de boutons et de textes indépendants. Le filtre facultatif travaille dans la copie et utilise [PixelCopy](https://developer.android.com/reference/android/view/PixelCopy) sur la surface de menu seule.
- Pendant les essais, un premier marquage signalé dans le journal demeurait invisible à l’écran. La copie utilise désormais un panneau enfant de la fenêtre Prime, sans autorisation de superposition système. Sur le menu réel, plusieurs offres marquées, le titre sélectionné et son descriptif sont visuellement recouverts. Les flèches restent utilisables. Le réglage **Non** a fait disparaître le masquage et arrêté le traitement dans le même processus, sans réinstallation.
- Le filtre dépend de la présence du panier jaune, de la disposition du menu et du cadre de sélection. Il peut être en retard, surtout lors d’une transition ou d’un aperçu. Certaines offres restent visibles et un titre inclus peut être masqué. En mode invité, le panier peut aussi désigner une souscription à Prime. Aucune vérification des droits d’un compte connecté n’a été effectuée.
- Aucun achat, abonnement, essai payant ou test de validation sur un compte Amazon. La touche OK est testée sur un **menu synthétique**. Seules les [restrictions d’achat du compte](https://www.primevideo.com/-/fr/help?csTools=510&nodeId=G26NRYUT8ATMMZRB) sont destinées à protéger les achats et les nouvelles souscriptions. La lecture du QR code affiché par le gestionnaire a retrouvé `https://www.primevideo.com/settings/parental-controls`.

![Masquage d’une offre dans un menu synthétique de contrôle](docs/filtre.png)

### Pourquoi l’ancienne version de Prime disait « hors ligne »

Lors des essais de la version 0.3.0, l’émulateur était en mode avion sans réseau par défaut. L’original Amazon et la copie présentaient alors exactement le même écran d’erreur, vérifié par empreinte. Avec une connexion, l’original et la copie accèdent tous deux au catalogue invité.

### Pourquoi Netflix reste en mode officiel

Avec Netflix 11.0.1 build 19770, le processus s’arrêtait sur cet émulateur après signature locale, y compris dans un témoin sans patch. Les 1 160 entrées vérifiées en dehors des fichiers de signature et du marqueur de provenance `stamp-cert-sha256` étaient identiques. Deux lancements ont donné le même arrêt avec signal 9. L’original restait au premier plan sur une erreur réseau. Ces observations historiques ne permettent pas d’attribuer l’arrêt à un mécanisme précis. Épure TV 0.4.0 ne propose plus de patch Netflix et ne supprime pas automatiquement une ancienne copie.

## Contrôles sur ordinateur et lecteurs de laboratoire

- Les tests Java vérifient la sélection à résolution constante, la distinction des cadences entières et fractionnaires, les horodatages et les temporisations (11 805 assertions). Ils vérifient aussi les couches et la fiabilité des données (233 assertions), les fenêtres du menu Prime (21 assertions) et les paniers, marges, zones de sélection et cas négatifs du filtre. Les 147 assertions de l’ancienne édition Profils sont comptées séparément.
- Les assistants Bash et PowerShell 7 ont été exercés avec un faux client ADB sous Linux. Les tests couvrent les cibles explicites, la connexion guidée, l’annulation, les accès optionnels, la révocation, l’échec d’installation et une empreinte erronée. Windows natif reste à vérifier.
- `scripts/test-copy-builder.sh` a créé les copies d’un lecteur de laboratoire dans deux versions, 700 et 701, avec une clé stable. Chaque résultat contient deux DEX et 16 appels vérifiés. Six cas de refus ont été testés. Il s’agit de Netflix, d’une signature de test en production, d’un mauvais paquet, d’une autre signature, d’une partie étrangère et d’une base répétée.
- Le bundle Morphe est chargeable, signé et vérifié par la clé publique fournie. Le test par défaut ajoute le suivi vidéo aux deux lecteurs de laboratoire compatibles. Le filtre Prime requiert une sélection explicite. Les essais négatifs couvrent un lecteur déjà patché, une application mobile et un lecteur sans point d’observation exploitable. Même avec sélection explicite, aucun patch n’est appliqué au paquet de Netflix.
- Les deux constructions Morphe locales sur les fichiers commerciaux ont aussi été auditées. Le filtre Prime a été activé pour cette série. Les versions, les noms, les permissions et les 11 bibliothèques natives sont conservés. Le passage par l’outil de fusion produit 4 DEX pour Prime Video et 7 pour Disney+. La variante séparable change l’identifiant de paquet et isole les autorités des fournisseurs. Ces fichiers restent locaux.
- Le contrôle SDK de Morphe porte sur un fichier intermédiaire sans signature. Un avertissement `apksigner failed on rebuilt.apk` est donc attendu à ce stade. Les APK locaux finaux sont alignés (`zipalign -c -P 16 4`) et signés avec les schémas v2 et v3. Les copies préparées sur ordinateur dépendent d’une autre clé que les copies créées sur la TV. Une signature locale ne donne aucun privilège d’éditeur.
- Le guide HTML a été contrôlé hors ligne avec Chromium et Playwright sur huit écrans et quatre largeurs de 320 à 1 280 pixels. Les commandes des trois systèmes et le repli en cas de refus du presse-papiers ont été testés sans requête réseau.
- Une compilation dans un répertoire temporaire, depuis l’archive des sources avec les dépendances en cache et une autre clé, a produit les mêmes 15 fichiers applicatifs hors signature. Les deux DEX, le manifeste et l’extension étaient identiques octet pour octet.

## Essais sur une image Android TV 11

Le second émulateur est une image Android TV x86 avec lanceur Leanback, en 1 280 × 720. Les fichiers vidéo sont des mires H.264 générées localement. Les applications de test reprennent des noms de paquets pour exercer le routage. Elles n’utilisent ni le code des plateformes ni leurs serveurs.

| Vérification | Résultat et limites |
| --- | --- |
| Masquage dans un menu simulé | Contrôle indépendant des pixels affichés. L’offre reconnue est masquée, le voisin inclus est conservé. OK et Entrée ne confirment pas la sélection masquée. Les flèches permettent de rejoindre et de valider le voisin. Le traitement se suspend lorsque la zone de lecture est occupée ou la fenêtre sécurisée. Il reprend à la sortie et accepte une surface d’aperçu distincte de petite taille. |
| Demande et retrait de mode | Fenêtres Android réelles et inventaire de modes simulé. Le test demande 23,976 Hz à la même résolution, vérifie la pause et la restauration à l’arrêt. Il respecte les changements du lecteur. La fenêtre de superposition ne prend pas le focus. Aucun signal HDMI physique n’est mesuré. |
| Suivi des applications non modifiées | Un même service observe successivement les lecteurs de test associés à Netflix, Prime Video et Disney+. Il reconnaît 23,976, 24 puis 25 i/s et se retire après chacune des trois lectures. |
| Guide ADB et adaptation | Les trois étapes du guide se parcourent à la télécommande. Les indicateurs détectent les deux accès accordés pendant l’affichage du guide. La validation lance le service et la lecture à 25 i/s est mesurée. Les deux autorisations sont révoquées en fin d’essai. |
| Périmètre des copies | Le gestionnaire de distribution refuse les signatures de laboratoire. L’écran des copies propose Prime Video et Disney+ seulement. Le dialogue de Netflix propose d’ouvrir l’application officielle et de régler son suivi. |
| Détection d’une mise à jour | Une édition de test distincte accepte uniquement le certificat du lecteur synthétique. La copie a été créée depuis la TV, avec confirmation dans l’installateur. Après activation des alertes, le remplacement de l’original de test 700 par le 701 a déclenché une notification Android 7300 et le bouton **Mettre à jour la copie**. La comparaison porte sur les applications installées, sans accès au catalogue du Play Store. |
| Installation par-dessus la copie | Après confirmation dans Android, le code de version de la copie passe de 700 à 701. La première date d’installation et l’empreinte du signataire restent identiques. La notification disparaît et les deux versions sont marquées à jour. L’extension dans les APK récupérés est identique à celle du gestionnaire livré. |
| Interrupteur de la copie | Après désactivation de l’adaptation depuis le gestionnaire, le même lecteur mis à jour a lu les 264 images d’une mire à 23,976 i/s. Les réglages ont été reçus sans décision de fréquence. Le choix du filtre Prime est indépendant. |

### Détection à partir des données d’affichage

Le test `DisplayTimingTests` passe par le détecteur du suivi ADB et sa temporisation. Il génère des temps d’affichage sur six fréquences de départ, de 50 à 120 Hz, en faisant varier la phase et en ajoutant une incertitude de ±40 µs. Les cadences proches de la saturation de l’écran sont exclues de cette série et font l’objet de tests distincts. Chaque séquence est contrôlée à plusieurs reprises pendant la lecture. Une seule décision de cadence erronée fait échouer le test.

| Horodatages simulés | Cadence correcte à la fin | Indéterminée à la fin |
| --- | ---: | ---: |
| Présentation effective, arrondie aux rafraîchissements de l’écran | 245 | 20 |
| Même cas avec 1,5 % de probabilité de perdre chaque image | 185 | 80 |
| Présentation demandée disponible en plus de la présentation effective | 265 | 0 |

Ces nombres décrivent le jeu de tests et ne prédisent pas un taux de réussite sur les services vidéo. Raccord peut laisser l’écran inchangé si les informations sont insuffisantes.

### Sept lectures sur la copie mise à jour

| Mécanisme de lecture | Mesure trouvée | Signal retenu |
| --- | --- | --- |
| MediaCodec synchrone | 23,976 i/s | Horodatages des buffers de sortie |
| MediaCodec asynchrone | 25 i/s | Horodatages des buffers de sortie |
| MediaCodec, libération par booléen | 29,970 i/s | Horodatages des buffers de sortie |
| MediaCodec synchrone | 24 i/s | Horodatages des buffers de sortie |
| MediaPlayer et indication de cadence explicite | 23,976 i/s | Surface vidéo |
| MediaCodec synchrone | 50 i/s | Horodatages des buffers de sortie |
| MediaCodec asynchrone | 59,940 i/s | Horodatages des buffers de sortie |

Chaque vidéo H.264 est générée localement. Les indications arrondies du conteneur ne suffisent pas à distinguer toutes les cadences. Pendant les lectures, le journal de l’observateur montre la cadence retenue puis le retour à l’état inactif. La mesure par indication de surface est testée séparément de la mesure par horodatages. Les sept essais ont aussi réussi sur les lecteurs de test patchés avec Morphe sur ordinateur.

## Provenance des originaux

Le fichier Netflix a servi à la comparaison historique. Les certificats des originaux ont été contrôlés sur chaque APK avant fusion. Les empreintes de certificats de référence sont documentées pour [Prime Video](https://www.apkmirror.com/apk/amazon-mobile-llc/prime-video-android-tv-android-tv/prime-video-android-tv-6-24-7v16-0-0-332-allabis-release/prime-video-android-tv-6-24-7v16-0-0-332-allabis-android-apk-download/), [Netflix](https://www.apkmirror.com/apk/netflix-inc/netflix-android-tv/netflix-android-tv-13-1-5-release/netflix-android-tv-13-1-5-android-apk-download/) et [Disney+](https://www.apkmirror.com/apk/disney/disney-android-tv/disney-android-tv-26-15-1rc1-2026-08-29-release/disney-android-tv-26-15-1rc1-2026-08-29-android-apk-download/). Ces pages peuvent porter sur d’autres versions du même signataire.

Les fichiers proviennent des pages publiques APKPure de [Prime Video](https://apkpure.net/prime-video-android-tv/com.amazon.amazonvideo.livingroom/download), [Netflix TV](https://apkpure.net/netflix-android-tv-app/com.netflix.ninja/download) et [Disney+](https://apkpure.net/disneyplus-app/com.disney.disneyplus/download). Les pages de téléchargement évoluent. Voici les empreintes des fichiers complets effectivement utilisés, distinctes de celles des certificats.

| Original | SHA-256 |
| --- | --- |
| Prime Video XAPK | `e73236612dcbaf599d2018f37bbf64c79c90f7e96d3847abe4e6f67b0aa6d0cf` |
| Netflix APK | `0dd3b3766c313ad2917ffe60e982e42e6ac100564b90ee97705c5519d6b49a4e` |
| Disney+ XAPK | `9df5f35ba9465194411290b8d0014dc1a7bd3c930c7c64f316f2b6d084c8565d` |

## Limites à connaître

- Les essais ne couvrent pas les comptes abonnés, les flux protégés, la qualité vidéo, le HDR, Dolby Vision, le son multicanal ou un téléviseur HDMI physique. Les APK modifiés peuvent être refusés au démarrage ou à la lecture par les services.
- Le paramètre [preferredDisplayModeId](https://developer.android.com/reference/android/view/WindowManager.LayoutParams#preferredDisplayModeId) exprime une préférence par fenêtre. [Android peut refuser un changement](https://developer.android.com/media/optimize/performance/frame-rate). Le test matériel doit comparer la fréquence de sortie au début de la vidéo, en cours de lecture et après l’arrêt.
- Le suivi des lecteurs officiels dépend des diagnostics SurfaceFlinger. [Le code Android 11](https://android.googlesource.com/platform/frameworks/native/+/refs/tags/android-11.0.0_r48/services/surfaceflinger/FrameTracker.cpp) distingue le temps de présentation voulu, le temps de présentation réel et la disponibilité de l’image. Une implémentation différente ou une surface masquée peut empêcher la mesure. L’incertitude entre 23,976 et 24 peut durer plusieurs dizaines de secondes.
- Le patch privilégie les horodatages quand ils existent. Si le décodeur ne les fournit pas, une indication de cadence explicite ou un format nominal peuvent manquer de précision. Des aperçus plein écran prolongés et des publicités peuvent encore être interprétés comme une lecture.
- Aucun APK commercial ni aucune clé privée n’est inclus dans le pack. L’application n’a pas été publiée sur Google Play.
