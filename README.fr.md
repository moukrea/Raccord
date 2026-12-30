<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/header-dark.png">
    <img src="assets/header-light.png" alt="Raccord" height="72">
  </picture>
</p>

<p align="center">
  <b>Raccord est une application libre et gratuite pour Android TV.<br>
  Elle est indépendante d’Amazon, de Netflix, de Disney et de Google.</b><br>
  <sub>Prime Video, Netflix, Disney+ et Android TV sont des marques de leurs propriétaires respectifs.</sub>
</p>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/screenshot-dark-fr.png">
    <img src="assets/screenshot-light-fr.png" alt="Raccord sur Android TV, adaptation automatique, trois lecteurs officiels et réglages" width="860">
  </picture>
</p>

**Un panoramique lent devrait rester fluide.** Sur une TV à 60 Hz, une image d’un film à
24 i/s peut rester affichée pendant trois rafraîchissements et la suivante pendant deux.
Raccord mesure la cadence pendant la lecture et demande à Android une fréquence qui donne le
même temps à chaque image. À l’arrêt, il retire sa demande.

- **Garde les applications officielles.** Après une configuration guidée, utilise Prime Video,
  Netflix et Disney+ comme d’habitude. Tu choisis les lecteurs à suivre et le démarrage avec la TV.
- **Suis chaque vidéo.** Un film à 23,976 i/s, un épisode à 24 i/s et une émission à 25 i/s peuvent
  utiliser des fréquences différentes à résolution constante. [Voir la démonstration](https://moukrea.github.io/Raccord/fr/#demo).
- **Vérifie avant de basculer.** Observe une vidéo sans changer l’affichage. Rouvre Raccord pour
  lire la dernière mesure. Android et ton équipement HDMI déterminent les modes utilisables.
- **Fais tout à la télécommande.** Tu peux créer une copie locale de Prime Video ou Disney+ sans
  ADB. Garde l’original et repère la petite signature blanche Raccord sous le logo du service.
  Pour Netflix, utilise l’application officielle.
- **Masque certaines offres en supplément.** Sur la copie Prime Video, le filtre expérimental
  reconnaît les tuiles marquées d’un sac jaune. Active les [restrictions d’achat Amazon](https://www.primevideo.com/settings/parental-controls)
  pour protéger les achats et abonnements.
- **Mets à jour depuis la TV.** Un bouton apparaît en haut de l’écran pour les nouvelles versions
  de Raccord. Tes copies ont leurs propres alertes pour les mises à jour du lecteur ou du patch.
- **Choisis l’apparence.** Français ou anglais, thème clair ou sombre, ou les réglages de la TV.

<p align="center">
  <a href="README.md">English</a> ·
  <a href="https://moukrea.github.io/Raccord/fr/">Guide illustré</a> ·
  <a href="https://moukrea.github.io/Raccord/fr/#demo">Démonstration</a> ·
  <a href="#installation">Installation</a> ·
  <a href="#premiers-pas">Premiers pas</a> ·
  <a href="#mises-à-jour">Mises à jour</a>
</p>

## Installation

Il te faut une TV ou un boîtier Android TV ou Google TV sous Android 8 ou plus récent.
Pour basculer, la TV doit proposer une fréquence compatible à la résolution actuelle.
Certains appareils masquent les horodatages ou ignorent la demande de changement.
[Essais et limites](VERIFICATION.md).

**Pour les applications officielles**, installe les [Platform-Tools de Google](https://developer.android.com/tools/releases/platform-tools)
sur un ordinateur avec `adb` dans le PATH. Lance la commande correspondant à ton ordinateur.

**macOS et Linux** — ouvre un terminal et lance

```sh
curl -fsSL https://github.com/moukrea/Raccord/releases/latest/download/install.sh | sh
```

**Windows** — ouvre PowerShell et lance

```powershell
irm https://github.com/moukrea/Raccord/releases/latest/download/install.ps1 | iex
```

L’assistant en anglais te guide pour l’association et te demande l’identifiant complet de la TV.
À cette étape, appuie sur Entrée pour annuler. Il installe Raccord, accorde l’accès étendu aux
diagnostics (`DUMP`) pour lire les temps d’affichage, puis autorise une superposition non interactive
d’un pixel pour demander un mode d’écran. Tu peux couper le débogage ensuite.
[Suivre les étapes en français](https://moukrea.github.io/Raccord/fr/#install).

**Tu préfères télécharger les fichiers ?** Décompresse le [pack complet](https://github.com/moukrea/Raccord/releases/latest/download/raccord.zip)
puis ouvre `Start.html`. Le guide fonctionne hors ligne. Tu peux placer le dossier `platform-tools`
à côté des assistants. **Pour les copies seules**, installe directement [raccord.apk](https://github.com/moukrea/Raccord/releases/latest/download/raccord.apk)
sur la TV et ouvre **Copies patchées**. La copie a une identité différente. Un service peut refuser
le démarrage, la connexion ou la lecture. Garde les originaux installés.

## Premiers pas

1. Vérifie les fréquences sous **Écran**. Si une seule est disponible, Raccord ne peut pas
   en demander une autre à cette résolution.
2. Choisis **Observer sans changer l’écran**. Lance une vidéo pendant une minute, puis reviens
   lire la mesure. S’il manque une autorisation, ouvre **Guide ADB et autorisations**.
3. Choisis **Adapter automatiquement** et relance la vidéo. Regarde les informations du signal
   sur la TV ou l’ampli pendant la lecture. Un bref écran noir peut accompagner la bascule HDMI.
4. Si tu veux garder le suivi après un redémarrage, active **Relancer au démarrage**.

[Créer une copie](https://moukrea.github.io/Raccord/fr/#copies) ·
[Filtrer les offres Prime](https://moukrea.github.io/Raccord/fr/#prime) ·
[Résoudre un problème d’affichage](https://moukrea.github.io/Raccord/fr/#troubleshooting)

## Mises à jour

Sélectionne la mise à jour en haut de l’écran, lis les changements et confirme dans Android.
Au premier usage, autorise Raccord à installer des applications. Tu peux aussi relancer la
commande d’installation ou installer le dernier APK par-dessus l’existant. C’est la marche
à suivre pour obtenir le bouton de mise à jour depuis une ancienne version.
**Conserve les données de Raccord** pour garder les clés de signature des copies.

Dans **Réglages et mises à jour**, choisis **Vérifier maintenant** ou désactive la recherche
automatique. Raccord contacte GitHub pour consulter les versions et télécharger l’APK que
tu choisis. Les mesures de lecture, la sélection des applications et les clés restent sur la TV.

Dans **Copies patchées**, choisis **Activer les alertes**. Après une mise à jour de l’original
par Google Play, choisis **Mettre à jour la copie**. Si Raccord indique **Patch disponible**,
choisis **Recréer la copie**. La nouvelle tuile sera installée en même temps. Confirme dans Android.

## Désinstallation

Retire d’abord les copies dont tu n’as plus besoin. Arrête le suivi et désinstalle Raccord
depuis les paramètres Android. Les originaux restent installés. Effacer les données de
Raccord ou le désinstaller supprime les clés servant à mettre les copies à jour.

## Questions

**Faut-il un boîtier en particulier ?** Raccord utilise les modes d’affichage Android, sans
dépendance à NVIDIA. La TV, l’ampli, le câble, le logiciel du boîtier et le lecteur peuvent
influencer le résultat.

**Peut-on se passer d’ADB ?** Oui pour les copies Prime Video et Disney+. Pour les originaux,
l’accessibilité ne fournit pas les horodatages nécessaires. Raccord a besoin des diagnostics.

**Est-ce que toutes les offres payantes disparaissent ?** Le filtre visuel ignore tes droits
d’accès. Il peut manquer une offre ou cacher un titre inclus. Utilise aussi l’onglet Prime ou
l’icône d’une chaîne à laquelle tu es abonné, et protège les achats chez Amazon.

**Faut-il Morphe ?** Raccord peut créer les copies sur la TV. Le [flux Morphe](https://github.com/moukrea/Raccord/releases/latest/download/patches-bundle.json)
et le [bundle de patchs](https://github.com/moukrea/Raccord/releases/latest/download/raccord.mpp)
sont disponibles séparément.

## Contribuer

Consulte le [guide de compilation et de test](CONTRIBUTING.md), les [retours de compatibilité](https://github.com/moukrea/Raccord/issues)
et la [politique de sécurité](SECURITY.md). Chaque version publie ses [empreintes SHA-256](https://github.com/moukrea/Raccord/releases/latest/download/SHA256SUMS)
et ses attestations de provenance GitHub.

Raccord et son extension Android sont sous [licence MIT](LICENSE). Le module Morphe facultatif
est sous [GPLv3](patches/LICENSE). Voir [NOTICE](NOTICE) et les [mentions du module](patches/NOTICE).
