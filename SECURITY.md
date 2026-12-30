# Sécurité de Raccord

## Signaler un problème

Utilise le [signalement privé GitHub](https://github.com/moukrea/Raccord/security/advisories/new) pour les problèmes de sécurité de la dernière version stable. Indique la version, le modèle de TV, les étapes et le résultat observé. Ne partage ni secrets, ni identifiants de compte, ni adresse ADB, ni journal système complet, ni APK tiers.

## Vérifier une release

Télécharge les fichiers depuis [les releases du dépôt](https://github.com/moukrea/Raccord/releases). Le fichier `SHA256SUMS` joint à la release couvre les téléchargements. Le fichier du même nom inclus dans le ZIP couvre le contenu du pack décompressé. Le certificat de signature Android est stable depuis les versions locales. L’identifiant du paquet reste `dev.cadence.companion`.

| Identité | Empreinte |
| --- | --- |
| Certificat Android, SHA-256 | `1b619fd425597e5c1c429dd13be44c0125a64ca0587d7a3e61a7349f59898682` |
| Bundle Morphe, empreinte publique | `ac4e 6ff9 9788 3c04` |

Exemples pour une machine équipée des outils Android et de GitHub CLI, en ayant téléchargé les fichiers concernés et le manifeste de la release.

```bash
sha256sum --check --ignore-missing SHA256SUMS
apksigner verify --print-certs raccord.apk
gh attestation verify raccord.apk --repo moukrea/Raccord
gh attestation verify raccord.zip --repo moukrea/Raccord
```

La somme de contrôle détecte les erreurs de téléchargement. Vérifie aussi la provenance et le signataire. Les artefacts de test des workflows ont des clés temporaires.

## Accès et données

- Le gestionnaire n’a pas d’accès Internet. Le suivi facultatif utilise les diagnostics Android et une fenêtre transparente. N’accorde les accès qu’à une installation de confiance. Le [guide](GUIDE.md) explique leur révocation.
- Le constructeur de copies traite les APK sur la TV. Les clés des copies restent propres à cette installation dans Android Keystore. Les copies conservent les fonctionnalités réseau des lecteurs d’origine. Elles ont leur propre espace de données.
- Le filtre visuel ne protège pas un compte contre des achats. Utilise les restrictions d’achat Prime Video.
- Pour une mise à jour, conserve les données de Raccord et installe le nouvel APK signé par-dessus l’existant.
