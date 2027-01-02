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

**Le décor avance par à-coups pendant un travelling ?** Raccord mesure la cadence de la
vidéo et demande à Android une fréquence qui laisse chaque image à l’écran aussi longtemps
que la précédente. À l’arrêt, il retire sa demande. Compare les deux pistes de la démo.

| Ce que tu remarques | Ce qui peut l’expliquer |
| --- | --- |
| [Judder](https://moukrea.github.io/Raccord/fr/#demo-judder) · le décor semble accélérer puis ralentir | À 24 i/s sur 60 Hz, une image dure trois rafraîchissements, la suivante deux. |
| [Micro-saccades](https://moukrea.github.io/Raccord/fr/#demo-micro) · une seule petite accroche de temps en temps | Un film à 23,976 i/s sur 24 Hz peut répéter une image environ toutes les 42 secondes. |
| [Cadence irrégulière](https://moukrea.github.io/Raccord/fr/#demo-pacing) · le générique défile par pas inégaux | À 25 i/s sur 60 Hz, cinq images se partagent douze rafraîchissements. À 50 Hz, chaque image en dure deux. |

Ces exemples illustrent un décalage entre vidéo et écran. Une connexion qui coupe, un lecteur
qui saute des images ou les saccades présentes dans le film demandent d’autres solutions.

- **Garde les applications officielles.** La configuration guidée permet de mesurer la cadence
  de Prime Video, Netflix et Disney+. Seul Netflix utilise ce parcours pour une resynchronisation
  HDMI. Quand Android ne distingue pas un aperçu Prime d’un programme, Raccord se limite à la mesure.
- **Suis chaque vidéo.** Un film à 23,976 i/s, un épisode à 24 i/s et une émission à 25 i/s peuvent
  utiliser des fréquences différentes à résolution constante. [Voir la démonstration](https://moukrea.github.io/Raccord/fr/#demo).
- **Vérifie avant de basculer.** Observe une vidéo sans changer l’affichage. Rouvre Raccord pour
  lire la dernière mesure. Android et ton équipement HDMI déterminent les modes utilisables.
- **Prépare l’écran avant la lecture.** Crée une [copie](https://moukrea.github.io/Raccord/fr/#copies)
  de Prime Video ou Disney+ sur la TV sans ADB. Sur la version compatible de Disney+, le lecteur
  se rouvre automatiquement. Sur Prime, choisis à nouveau **Lecture** ou **Reprendre** si le message
  le demande. La [reprise auto](https://moukrea.github.io/Raccord/fr/#copies) peut répéter OK une seule
  fois sur le même titre inclus. Cette option expérimentale est désactivée par défaut.
  La marque blanche Raccord distingue chaque copie.
  Netflix utilise uniquement l’original.
- **Choisis ton menu Prime.** Masque chaque rubrique séparément et choisis la page de démarrage
  quand tu masques Accueil. Le [filtre expérimental](https://moukrea.github.io/Raccord/fr/#prime)
  masque Abonnements, Boutique et les raccourcis de chaînes reconnus. Il rapproche les titres
  restants et remonte la première rangée quand il reconnaît un bandeau payant.
  Certaines offres peuvent encore apparaître.
  Active les [restrictions d’achat Amazon](https://www.primevideo.com/settings/parental-controls)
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

**[Suis l’installation pas à pas](https://moukrea.github.io/Raccord/fr/#install)** pour garder les
trois applis officielles. Prends la télécommande, laisse la TV allumée et ouvre le guide sur ton
ordinateur. Choisis Windows, macOS ou Linux. Le guide indique où cliquer, quelle ligne copier et
comment reconnaître l’écran de ta TV. L’assistant peut récupérer l’outil de connexion de Google
(ADB) avec ton accord. Tu peux aussi le lancer directement avec une des commandes ci-dessous.

**macOS et Linux** — ouvre un terminal et lance

```sh
curl -fsSL https://github.com/moukrea/Raccord/releases/latest/download/install.sh | sh
```

**Windows** — ouvre PowerShell et lance

```powershell
irm https://github.com/moukrea/Raccord/releases/latest/download/install.ps1 | iex
```

Tape **F**, puis **Entrée**. Choisis **1** pour installer et adapter automatiquement.
Suis les indications de la TV et de l’assistant pour la connexion. Sélectionne ta TV par son
numéro et vérifie le modèle avant de confirmer. L’assistant installe Raccord, lui donne un accès
étendu aux diagnostics pour lire la cadence et l’autorise à demander une fréquence via une
superposition transparente d’un pixel. Désactive le débogage à la fin. Pour retirer ces deux
accès, relance l’assistant et choisis **4** au menu des actions.

**Sans ordinateur pour le suivi des copies** · Installe [raccord.apk](https://github.com/moukrea/Raccord/releases/latest/download/raccord.apk)
sur la TV et suis [le parcours sans ADB](https://moukrea.github.io/Raccord/fr/#copies) pour Prime Video
ou Disney+. Garde les originaux. Une copie peut être refusée au démarrage, à la connexion ou à la lecture.

**Tu as déjà une copie ?** Mets Raccord à jour et ouvre la fiche de l’appli. Si tu vois
**Mettre à jour le module**, choisis cette option, confirme le téléchargement et l’installation,
puis appuie sur Retour. Tes sources et tes choix sont conservés. Pour appliquer un nouveau patch
intégré, choisis **Mettre à jour la copie → Recréer la copie → Préparer → Installer la copie**.
Si tu mets seulement Raccord à jour, la copie garde son ancien code.

**Pour garder le guide hors ligne**, décompresse le [pack complet](https://github.com/moukrea/Raccord/releases/latest/download/raccord.zip)
et ouvre `Start.html`.

## Premiers pas

1. Choisis **Prime Video**, **Netflix** ou **Disney+** pour ouvrir l’appli ou régler son suivi.
   Les fiches de Prime Video et Disney+ regroupent aussi la copie, les sources de patchs et les
   alertes de mise à jour. Appuie sur Retour pour retrouver les commandes de l’écran.
2. Choisis **Observer sans changer l’écran**. Lance une vidéo pendant une minute, puis reviens
   lire la mesure. S’il manque une autorisation, ouvre **Guide ADB et autorisations**.
3. Choisis **Adapter automatiquement** et relance la vidéo. Regarde les informations du signal
   sur la TV ou l’ampli pendant la lecture. Un bref écran noir peut accompagner la bascule HDMI.
4. Si tu veux garder le suivi après un redémarrage, active **Relancer au démarrage**.

[Créer une copie](https://moukrea.github.io/Raccord/fr/#copies) ·
[Filtrer les offres Prime](https://moukrea.github.io/Raccord/fr/#prime) ·
[Résoudre un problème d’affichage](https://moukrea.github.io/Raccord/fr/#troubleshooting)

## Patchs Morphe facultatifs

Choisis **Prime Video** ou **Disney+**, puis **Sources et patchs Morphe**. Installe le
module proposé par Raccord. Tu peux consulter **TV Stream Patches**, ajouter un dépôt GitHub
ou ouvrir un fichier `.mpp` signé. Vérifie l’auteur avant d’accepter. Le code ajouté s’exécute
avec les autorisations du lecteur. Chaque sélection concerne une seule appli et prend effet
quand tu recrées et installes sa copie. [Choisir ou retirer un patch](https://moukrea.github.io/Raccord/fr/#patches).

## Mises à jour

Sélectionne la mise à jour en haut de l’écran, lis les changements et confirme dans Android.
Au premier usage, autorise Raccord à installer des applications. Tu peux aussi relancer la
commande d’installation ou installer le dernier APK par-dessus l’existant. C’est la marche
à suivre pour obtenir le bouton de mise à jour depuis une ancienne version.
**Conserve les données de Raccord** pour garder les clés de signature des copies.

Dans **Réglages et mises à jour**, choisis **Vérifier maintenant** ou désactive la recherche
automatique. Raccord contacte GitHub pour consulter les versions et télécharger l’APK que
tu choisis. Les mesures de lecture, la sélection des applications et les clés restent sur la TV.

Choisis l’appli, puis **Gérer la copie et ses mises à jour** et active **Alertes de mise à jour
de la copie**. Après une mise à jour de l’original par Google Play, choisis **Mettre à jour la copie**.
Si Raccord indique **Patch disponible**,
choisis **Recréer la copie**. La nouvelle tuile sera installée en même temps. Confirme dans Android.

## Désinstallation

Retire les copies et le module Morphe éventuel. Arrête le suivi et désinstalle Raccord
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

Raccord et son extension Android sont sous [licence MIT](LICENSE). Le [bundle de patchs](patches/LICENSE)
et le [module TV Morphe](morphe/README.md) facultatifs sont sous GPLv3. Voir [NOTICE](NOTICE).
