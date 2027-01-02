# Security

## Report a problem

Use [private reporting on GitHub](https://github.com/moukrea/Raccord/security/advisories/new)
for issues affecting the latest stable version. Include a short reproduction, device model,
Android version and observed result. Leave out account data, keys, ADB addresses, full system
logs and third-party APKs.

## Verify the public release

| Identity | Value |
| --- | --- |
| Android package | `dev.cadence.companion` |
| Optional module package | `dev.cadence.addon` |
| Android certificate for both APKs, SHA-256 | `1b619fd425597e5c1c429dd13be44c0125a64ca0587d7a3e61a7349f59898682` |
| Morphe signing fingerprint | `ac4e 6ff9 9788 3c04` |

Download the assets and `SHA256SUMS` from the same
[release](https://github.com/moukrea/Raccord/releases). The ZIP also has its own internal
manifest. Use the Android Build Tools and GitHub CLI to check the signer and provenance.

```sh
sha256sum --check --ignore-missing SHA256SUMS
apksigner verify --print-certs raccord.apk
apksigner verify --print-certs raccord-morphe.apk
gh attestation verify raccord-morphe.apk --repo moukrea/Raccord
gh attestation verify raccord.apk --repo moukrea/Raccord
gh attestation verify raccord.zip --repo moukrea/Raccord
gh attestation verify SHA256SUMS --repo moukrea/Raccord
```

Checksums detect incomplete and changed downloads. Files and checksums from the same server
share a trust boundary. Verify the release attestation and signing identity independently.
Test artifacts use temporary keys. Install public builds from GitHub Releases.

## Access and data

- **Timing.** The observer has broad Android diagnostic access when you grant `DUMP`. It reads
  SurfaceFlinger timings on the TV. A transparent, non-interactive one-pixel overlay requests
  a refresh rate. [Revoke both permissions](GUIDE.md#manual-commands) when you no longer need them.
- **Network.** Raccord contacts GitHub over HTTPS for app updates and user-requested module
  and patch downloads. GitHub sees the requested project,
  the connection address and a generic client name. The manager sends no viewing history,
  app list, account details or signing keys. Disable automatic checks in **Settings and updates**.
  Manual checks and downloads still work. Opening a store or an Amazon link hands control to
  the relevant app or browser.
- **Installation.** The updater checks the release metadata, APK length and SHA-256, package,
  version and installed signer before requesting Android confirmation. Both the updater and the
  copy builder use Android's install-apps permission. You can turn it off after installation.
- **Copies.** Processing takes place on the TV. Each supported original and its splits must
  pass publisher checks. Copies have their own storage, network access and local Android
  Keystore identities. Removing Raccord or its data loses those keys. Keep the originals.
- **Extra patches.** Install only modules with the Raccord certificate and the same app version.
  The service has its own UID, no requested Android permissions and no access to the copy
  signing keys. It checks signatures before presenting a source. Listing patches already
  loads executable code in that service. Check the key with the author before trusting it.
  The manager accepts DEX changes only. A selected patch can still read or change player
  data and use the player's network access. No signature check guarantees good behavior.
  Removing the module leaves installed copies unchanged. Clear the selection and rebuild
  the copy, or remove that copy from the TV.
- **Setup.** Start the installer only from a release you trust. The guided flow can fetch
  [Platform-Tools](https://developer.android.com/tools/releases/platform-tools) from Google
  after consent. It checks a pinned SHA-256 before extraction. Authorize only your own
  computer, use a trusted network, then disable debugging on the TV.
- **Playback inside a copy.** The extension reads numeric timing, player state and view geometry.
  The Disney+ transition keeps the player's own explicit launch request in memory for one
  retry within the same app and task. The Prime copy checks for a recent remote selection.
  These operations send no title, intent, key input or session data to Raccord.
- **Prime menus.** Enabling a menu change, offer filtering or auto-resume allows the copy to examine its
  own supported menu surface in memory. It clears working pixels after each scan. A filtered menu
  can retain the last accepted frame inside its own window while a selection moves. The display
  buffer is cleared when hidden. Raccord never captures the display, player buffer or a secure
  window. Navigation can forward arrows to skip tabs, Store or recognized offers. It never queues OK.
- **Prime auto-resume.** Off by default. Only a managed Prime copy with automatic matching and
  explicit consent can repeat a short OK or Enter once inside the same foreground window.
  The check uses temporary comparisons of the title area, focused play button, check mark and
  English or French inclusion label before and after the switch. No system input permission is used.
  An arrow cancels. Visual recognition can fail in either direction. It cannot verify entitlements
  or prevent an accidental charge. Leave this option off if you share the TV with children.
- **Purchases.** The offer filter is a display preference. Set up purchase restrictions with
  [Amazon](https://www.primevideo.com/settings/parental-controls). Never enter your PIN in Raccord.
