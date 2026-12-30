# Contribuer à Raccord

Les correctifs passent par une pull request vers `main`. Utilise un titre [Conventional Commits](https://www.conventionalcommits.org/fr/v1.0.0/) comme `fix(tv): restaurer le mode à la pause`. Une fusion par squash reprend ce titre. Les commits directs sur `main` suivent la même convention.

## Repères

| Dossier | Contenu |
| --- | --- |
| `companion/src/main` | L’application TV, le service de suivi, les réglages et l’installation des copies |
| `companion/src/engine` | Vérification des éditeurs, manifeste, DEX et signature des copies |
| `shared/src` | Calcul de cadence et sélection des modes d’affichage |
| `extensions/extension/src` | Observation de la lecture dans la copie et filtre visuel |
| `patches/` | Module facultatif pour Morphe et génération de son index, sous GPLv3 |
| `scripts/`, `tests/` | Compilation, assistants, contrôles et lecteurs synthétiques |
| `tools/`, `.github/workflows/` | Calcul des versions, vérifications sur TV, signature et publication |

## Avant d’ouvrir une pull request

Suis les instructions du [README](README.md) pour le SDK Android et JDK 21. Les commandes suivantes fonctionnent sans TV ni identifiants de service vidéo.

```bash
python3 tools/test_release.py -v
scripts/test.sh
scripts/test-setup.sh
shellcheck -S warning scripts/*.sh tools/*.sh
scripts/companion.sh
```

Pour tester toute la compilation dans un clone neuf sous Linux, installe FFmpeg, Playwright 1.56 avec Chromium, les composants Android et les outils du README. Lance `H264_ENCODER=libx264 tools/ci-build.sh`. Le script refuse un répertoire avec des clés locales. L’archive d’essai contient des signatures jetables. Une clé de test ne peut pas mettre à jour un APK officiel de Raccord.

Pour les essais Android TV, utilise la CI ou un environnement Linux avec KVM et un SDK jetable. Le script `tools/with-tv.sh` crée une TV Android 11 ou 14 éphémère, vérifie le niveau d’API, le nom de l’AVD et le statut QEMU avant toute installation, puis ferme l’émulateur. Les lecteurs de laboratoire ont des identifiants de paquets de services réels. Ne les installe jamais sur une télévision personnelle.

Après `tools/ci-build.sh`, tu peux reproduire les tests Android TV. La suite de lecture vérifie le suivi des originaux, le filtre du menu et les lecteurs traités par Morphe sur les deux versions d’Android. La suite de gestion des copies sur Android TV 11 passe par le gestionnaire de test et l’installateur Android pour créer une copie, recevoir une alerte, mettre à jour la copie et lire les vidéos de test.

```bash
TV_API=30 tools/with-tv.sh tools/check-tv.sh
TV_API=34 tools/with-tv.sh tools/check-tv.sh
TV_API=30 tools/with-tv.sh python3 -u tools/check-copies.py
```

Ne joins ni APK d’un éditeur, ni certificat privé, ni fichier de compte. Pour un problème de détection, donne la version d’Android, le modèle, la cadence et le mode vus dans Raccord, la fréquence affichée par le téléviseur et l’état après arrêt. Les captures doivent rester anonymes.

## Publication

Le workflow [Release](https://github.com/moukrea/Raccord/actions/workflows/release.yml) lance les mêmes contrôles que les pull requests. Une modification du produit ou des fichiers livrés déclenche une publication automatique. Les changements de tests, de CI ou de présentation du dépôt attendent la prochaine version. Les notes les incluent alors. Un changement du guide d’installation embarqué compte comme une modification du produit.

| Changement depuis le dernier tag | Version suivante |
| --- | --- |
| `feat!:`, `fix(tv)!:` ou pied de commit `BREAKING CHANGE:` | Majeure |
| `feat:` ou `feat(tv):` | Mineure |
| Autres changements | Corrective |

La première release GitHub est `v0.5.0`, avec le code Android 5 et le bundle Morphe 1.2.0. Chaque publication incrémente le code Android et applique au bundle le même type d’incrément que pour l’application. Le calcul part de l’historique complet des tags `vX.Y.Z`. Conserve les tags publiés. Le workflow applique ces valeurs dans le répertoire de compilation et dans les sources du ZIP sans créer de commit de version.

```bash
python3 tools/release.py plan --notes /tmp/raccord-notes.md
gh workflow run release.yml --ref main -f try_only=true
gh workflow run release.yml --ref main -f force=true
```

La commande `try_only` exerce le parcours d’essai et conserve le ZIP temporaire dans les artefacts du run. La commande `force` permet de publier des changements en attente. Un commit déjà publié ne reçoit pas de deuxième release. Une autre branche ne publie jamais.

Les essais utilisent des clés jetables. Sur `main`, après validation, un autre runner signe les fichiers déjà compilés. Le job ne lance ni Gradle ni les lecteurs de laboratoire avec les clés de diffusion. Les secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD` et `MORPHE_SIGNING_KEY` sont réservés à l’environnement GitHub `release`. La CI compare les signatures au certificat Android attendu et à `morphe-signing.pub`. Sur deux TV virtuelles, Android 11 et 14, elle installe ensuite la dernière version publique et la met à jour avec le nouvel APK. Pour la première release, elle teste l’installation puis la réinstallation. La publication génère une attestation de provenance et une liste SHA-256.

Après publication, un job en lecture seule retélécharge les fichiers sans authentification, les compare aux fichiers signés et vérifie la provenance du manifeste, de l’APK, du bundle et du ZIP. En cas d’indisponibilité temporaire, relance uniquement le job en échec. Pour retirer une release défectueuse du téléchargement recommandé, marque-la comme préversion et publie le correctif avec un numéro supérieur. Ne réutilise jamais l’ancien numéro.

L’application et le module Morphe n’ont pas la même licence. Voir les [notices](NOTICE) et le [dossier du module](patches/LICENSE).
