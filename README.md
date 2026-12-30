<p align="center"><img src="docs/mark.svg" width="72" alt=""></p>
<h1 align="center">Raccord</h1>
<p align="center">La fréquence de ta télé au rythme de la vidéo.</p>
<p align="center">
  <a href="https://github.com/moukrea/Raccord/releases/latest"><img alt="Version publiée" src="https://img.shields.io/github/v/release/moukrea/Raccord?label=version&amp;color=15816c"></a>
  <a href="https://github.com/moukrea/Raccord/actions/workflows/release.yml"><img alt="Tests et publication" src="https://github.com/moukrea/Raccord/actions/workflows/release.yml/badge.svg?branch=main"></a>
  <a href="LICENSE"><img alt="Application sous MIT" src="https://img.shields.io/badge/app-MIT-15816c"></a>
</p>

**[Télécharger le pack complet](https://github.com/moukrea/Raccord/releases/latest/download/raccord.zip)** · [APK seul](https://github.com/moukrea/Raccord/releases/latest/download/raccord.apk) · [Guide](GUIDE.md) · [Essais et limites](VERIFICATION.md) · [Vérifier la signature](SECURITY.md)

Raccord mesure la cadence des vidéos sur Android TV et demande à Android une fréquence compatible, à la résolution de l’écran. À l’arrêt, il retire cette demande. Tout se pilote à la télécommande. Le suivi vise Android TV 8 et les versions suivantes, sans dépendance à un boîtier particulier.

![Accueil de Raccord](docs/raccord.png)

| Fonction | Prime Video | Netflix | Disney+ |
| --- | --- | --- | --- |
| Suivi de l’application officielle avec ADB au départ | Oui | Oui | Oui |
| Création d’une copie locale facultative sans ADB | Oui | Non | Oui |
| Masquage du panier jaune dans une copie compatible | Sur demande | — | — |

Sur un émulateur Android 11, le suivi externe a estimé 25 i/s sur un aperçu de Prime Video en mode invité avec l’application officielle. La détection d’un flux protégé et la sortie HDMI effective restent à confirmer pour chaque couple lecteur et appareil.

## Installation

1. Télécharge [raccord.zip](https://github.com/moukrea/Raccord/releases/latest/download/raccord.zip). Décompresse-le sur ton ordinateur et ouvre `Demarrer.html`.
2. Pour suivre les trois applications officielles, installe les [Platform-Tools](https://developer.android.com/tools/releases/platform-tools) puis lance `bash setup-tv.sh --guide` ou `.\setup-tv.ps1`. Le guide explique comment identifier la bonne TV et vérifier les accès accordés.
3. Choisis **Adapter automatiquement** sur la TV. Tu peux ensuite couper le débogage et éteindre l’ordinateur. Aucune cadence fixe à saisir.

Pour une copie, installe simplement `raccord.apk` sur la TV et ouvre **Copies patchées**. Pour le filtre, choisis **Prime Video · Catalogue et achats**. L’activation est explicite et séparée de la cadence. Tu peux modifier les deux réglages ensuite, puis rouvrir la copie. Le filtre recouvre certaines tuiles mais peut en manquer. Pour protéger les achats et les nouvelles souscriptions, [active les restrictions d’achat Amazon](https://www.primevideo.com/-/fr/help?csTools=510&nodeId=G26NRYUT8ATMMZRB).

Pour mettre à jour Raccord, installe le [nouvel APK](https://github.com/moukrea/Raccord/releases/latest/download/raccord.apk) par-dessus l’existant. Les mises à jour depuis Cadence TV 0.3.0 ou Épure TV 0.4.0 conservent le paquet `dev.cadence.companion`. L’identité des copies Prime Video et Disney+ reste compatible avec leurs clés de signature locales.

## Releases et contributions

Les pull requests passent par la [CI](https://github.com/moukrea/Raccord/actions/workflows/ci.yml). Le workflow [Release](https://github.com/moukrea/Raccord/actions/workflows/release.yml) teste les changements de `main`, calcule la version, signe les livrables et essaie la mise à jour sur Android TV avant de publier. Les [instructions de contribution](CONTRIBUTING.md) décrivent le calcul des versions et les essais sans publication.

Le bundle facultatif [raccord.mpp](https://github.com/moukrea/Raccord/releases/latest/download/raccord.mpp) peut être téléchargé séparément. Pour les clients Morphe qui acceptent une URL JSON, utilise [le flux des versions stables](https://github.com/moukrea/Raccord/releases/latest/download/patches-bundle.json). Compare l’empreinte à celle de la [clé publique](morphe-signing.pub). Les copies gérées sur la TV ne nécessitent aucune installation de Morphe.

## Fonctionnement

- **Applications officielles.** Un service de premier plan démarré par l’utilisateur recueille les horodatages exposés par SurfaceFlinger avec `DUMP`. L’analyse retient les seules couches SurfaceView des trois paquets choisis dans le gestionnaire. Les copies sont exclues. Une vérification supplémentaire de la géométrie des deux couches du menu Ignite peut écarter les petites vidéos de présentation sur Prime. Une fenêtre transparente de 1 pixel sans interaction demande le mode compatible grâce à `SYSTEM_ALERT_WINDOW`. Le mode observation se contente des diagnostics. Aucun service d’accessibilité, accès réseau ou enregistrement d’écran dans le gestionnaire.
- **Mesure.** Le code privilégie les horodatages de présentation demandés. Pour les horodatages arrondis aux cycles de l’écran, il attend de pouvoir distinguer les cadences fractionnaires des entières. Il laisse le mode inchangé quand la cadence reste ambiguë, la surface est absente ou la fréquence n’est pas disponible à résolution identique.
- **Copies sur la TV.** Le constructeur vérifie le paquet et le certificat de chaque APK, adapte les identifiants locaux, ajoute l’extension DEX et signe chaque partie avec la clé Android Keystore du lecteur. L’utilisateur confirme chaque installation. Les versions sont comparées à l’original installé. Le gestionnaire distribue seulement deux booléens par IPC aux copies locales après vérification de leur UID, de leur signature et du marqueur de version.
- **Lecture dans les copies.** L’extension observe la configuration vidéo, les dates de présentation des images et les indications de cadence disponibles dans la couche Java. Elle applique la préférence dans la fenêtre du lecteur et la retire à l’arrêt. Les images du film, les données audio et les clés de lecture ne sont pas nécessaires pour cette mesure.
- **Filtre Prime.** Avec accord explicite, l’extension échantillonne la surface de menu `ignite_surface` lorsque le lecteur est absent ou réduit à une vignette d’aperçu. Elle exclut les surfaces du lecteur. Elle vérifie la forme du panier, la position de la vignette et le cadre de sélection sur des dispositions TV reconnues. Les pixels sont effacés après analyse. Le filtre recouvre les vignettes reconnues et laisse les autres à leur place, sans modifier les réponses d’Amazon ni connaître les droits du compte. Les restrictions d’achat Amazon restent indispensables.
- **Limites.** La fréquence choisie est une préférence Android. Certains boîtiers l’ignorent. Une copie change l’identité du signataire et le service peut refuser la connexion ou la lecture. Raccord ne modifie aucun contrôle d’intégrité, paiement ou mécanisme de protection vidéo.

## Compiler l’application

Les scripts ont été utilisés sous Linux avec JDK 21, Bash, Python 3.11 ou plus récent, curl, OpenSSL, zip, Android SDK Platform 35 et Build Tools 36.0.0. `ANDROID_HOME` indique le SDK et `BUILD_TOOLS` permet de choisir une autre installation compatible. Les tests de lecture nécessitent aussi FFmpeg et un encodeur H.264.

```bash
export ANDROID_HOME="$HOME/Android"
scripts/test.sh
scripts/test-setup.sh
scripts/companion.sh
```

Le résultat est `companion/build/raccord.apk`. Les identités de signature Android de cet ordinateur restent dans `.work/signing/`. Conserve les fichiers de ce répertoire si tu veux installer tes mises à jour par-dessus une installation déjà signée. Une compilation neuve ne possède pas la clé de l’APK fourni.

La première compilation télécharge trois dépendances aux versions et empreintes SHA-256 fixées dans `scripts/copy-deps.py`. Les classes de framework Android et les ressources d’exemple sont exclues de la bibliothèque embarquée. La construction du gestionnaire n’exige aucune clé privée Morphe. Les notices de ces bibliothèques se trouvent dans `companion/src/main/notices` et dans les ressources de l’APK.

## Compiler le bundle Morphe et le pack

Le bundle indépendant `raccord.mpp` étend [Morphe](https://morphe.software/). Sa construction nécessite également la plateforme Android 37.0 pour l’extension. Le code distribué contient uniquement la clé publique `morphe-signing.pub` de l’édition fournie.

Sur une **copie neuve** des sources dépourvue de clé privée, déplace d’abord `morphe-signing.pub` vers `edition-originale.pub` puis lance `./gradlew :patches:generateSigningKey`. Si le projet possède déjà `morphe-signing.key`, conserve la paire existante. Ne diffuse aucune clé privée.

```bash
./gradlew --no-daemon buildAndroid :patches:generatePatchesList
scripts/companion.sh
python3 scripts/package.py
(cd dist && sha256sum --check SHA256SUMS)
```

Le pack `dist/raccord.zip` inclut le gestionnaire, le guide, les deux assistants, le bundle signé, sa clé publique, les licences et les sources. Le script contrôle le manifeste, les signatures, les certificats acceptés, l’extension et les deux DEX du gestionnaire. Les clés locales, les APK de test, les APK des plateformes et les sorties de travail sont exclus.

## Préparer une copie sur ordinateur

La TV suffit pour l’usage habituel. Sur ordinateur, les scripts acceptent un paquet local, vérifient sa signature et utilisent le bundle Morphe. Ils demandent les Build Tools et le SDK Android. Aucun lecteur commercial ni clé privée n’est redistribué.

```bash
scripts/patch-separate.sh /chemin/vers/prime-tv.xapk /chemin/vers/disney-tv.xapk
PRIME_FILTER=1 scripts/patch-separate.sh /chemin/vers/prime-tv.xapk
```

Le premier exemple laisse le filtre désactivé. Le second active le patch **Hide paid Prime Video offers** en plus de **Match video frame rate**. Le résultat destiné à coexister avec l’original se trouve dans `local/separees/`. Les APK intermédiaires `local/*-raccord.apk` gardent le paquet d’origine et ne peuvent pas mettre à jour l’original signé par l’éditeur. Ne désinstalle pas l’original pour les utiliser. Les scripts ne proposent aucun patch pour Netflix.

Le mode ordinateur conserve ses propres clés et les choix du patch à la création. Il ne permet pas de passer ensuite à la signature de la TV pour une même installation. Une copie créée par une autre clé apparaît avec **Autre signature** dans Raccord.

## Reproduire les essais

Les tests ADB de développement sont réservés aux appareils virtuels jetables contrôlés par les scripts. Les fichiers de laboratoire reprennent les noms de paquets pour les tests du détecteur, avec leur propre lecteur et certificat. Aucun ne doit être installé sur une TV personnelle.

| Vérification | Point d’entrée |
| --- | --- |
| Cadence, temporisations, modes et catalogue simulé | `scripts/test.sh` |
| Assistants sans appareil réel | `scripts/test-setup.sh` et `TEST_PS=1 scripts/test-setup.sh` avec PowerShell 7 |
| Guide hors ligne, Playwright et Chromium | `python3 scripts/test-guide.py` ou `python3 scripts/test-guide.py dist` |
| Génération du QR code de paramètres, si besoin | `python3 scripts/pin-code.py` avec le module `qrcode`. Le vecteur fourni suffit pour compiler. |
| Lecteurs synthétiques signés, versions 700 et 701 | `scripts/copy-fixtures.sh` puis `scripts/companion.sh copy-lab` |
| Signature des copies et cas de refus | `scripts/test-copy-builder.sh` |
| Observation externe puis adaptation automatique | `scripts/test-companion.sh` puis `scripts/test-automatic.sh` |
| Menu Android, masquage, touches et lecteur simulé | `scripts/test-catalogue.sh` sur un émulateur cadencetv sans copie préexistante |
| Fenêtres Android et modes simulés | `scripts/test-window.sh` |
| Sept lectures sur la copie du gestionnaire | `scripts/test-emulator.sh --copy dev.cadence.alt.prime` |
| Bundle Morphe et cas négatifs | `scripts/fixture.sh`, `scripts/test-morphe.sh` puis `scripts/test-guards.sh` |
| Sept lectures avec le bundle sur un émulateur frais | `scripts/test-emulator.sh` |
| Démarrage hors ligne dans un environnement ARM de test | `scripts/test-coexist.sh installed` ou `scripts/test-coexist.sh desktop` |

L’APK de laboratoire accepte exclusivement le certificat de test. L’application distribuée n’accepte que les deux signatures d’éditeur connues pour construire les copies. Le nom de paquet Netflix n’est conservé que pour le suivi du lecteur officiel et les essais de non-régression.

## Dépendances et licence

L’application Android TV, son extension et les outils originaux sont sous [licence MIT](LICENSE). Le module facultatif `patches/`, adapté du [modèle de Morphe](https://github.com/MorpheApp/morphe-patches-template), reste sous [GPLv3](patches/LICENSE) avec sa [notice](patches/NOTICE). Ce module est distribué séparément de l’APK. Les dépendances gardent leurs propres [notices](NOTICE). Projet indépendant sans affiliation avec Morphe, NVIDIA ou les fournisseurs de vidéo.

- [ARSCLib](https://github.com/MorpheApp/ARSCLib/tree/07bc67108b) traite le manifeste binaire et les références de ressources.
- [smali-dexlib2 de Google](https://github.com/google/smali) lit et écrit les fichiers DEX.
- [apksig](https://android.googlesource.com/platform/tools/apksig/) vérifie et signe les archives Android.
