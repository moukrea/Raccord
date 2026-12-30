<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/header-dark.png">
    <img src="assets/header-light.png" alt="Raccord" height="72">
  </picture>
</p>

<p align="center">
  <b>Raccord is a free, open-source app for Android TV.<br>
  It is independent of Amazon, Netflix, Disney and Google.</b><br>
  <sub>Prime Video, Netflix, Disney+ and Android TV are trademarks of their respective owners.</sub>
</p>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/screenshot-dark.png">
    <img src="assets/screenshot-light.png" alt="Raccord on Android TV with frame rate matching, three official players and settings" width="860">
  </picture>
</p>

**A slow camera pan should look smooth.** On a 60 Hz TV, a 24 fps film can spend three refreshes
on one frame and two on the next. Raccord measures the video as it plays and asks Android for a
refresh rate that gives each frame equal time. When playback stops, it releases the request.

- **Keep the official apps.** Watch Prime Video, Netflix and Disney+ as usual after a one-time
  guided setup. Choose which players Raccord follows and whether to start at boot.
- **Follow each video.** A film at 23.976 fps, a 24 fps episode and a 25 fps broadcast can use
  different modes at the same resolution. [See how the timing works](https://moukrea.github.io/Raccord/en/#demo).
- **Check before switching.** Observe a title without changing the display. Reopen Raccord to see
  the last measurement. Android and your HDMI equipment decide which modes actually work.
- **Use the remote.** Optionally build a separate Prime Video or Disney+ copy on the TV without
  ADB. Keep the original and look for the small white Raccord mark under the player's logo.
  Netflix uses the official app only.
- **Hide some extra offers.** The Prime Video copy can hide tiles marked with a yellow shopping bag.
  The filter is experimental. Use [Amazon purchase restrictions](https://www.primevideo.com/settings/parental-controls)
  to protect purchases and subscriptions.
- **Update from the TV.** A button in the top bar shows new Raccord releases. Separate alerts
  let you know when Google Play updates a player or Raccord has a new patch for your copy.
- **Make yourself at home.** English and French, light and dark, or follow the TV's settings.

<p align="center">
  <a href="README.fr.md">Français</a> ·
  <a href="https://moukrea.github.io/Raccord/en/">Illustrated guide</a> ·
  <a href="https://moukrea.github.io/Raccord/en/#demo">Try the demo</a> ·
  <a href="#install">Install</a> ·
  <a href="#first-steps">First steps</a> ·
  <a href="#updates">Updates</a>
</p>

## Install

You need Android TV or Google TV running Android 8 or later. To switch, the TV or box must
expose a compatible refresh rate at your current resolution. Some players and devices hide
frame timing or ignore display requests. [What has been tested](VERIFICATION.md).

**For the official apps**, install Google's [Platform-Tools](https://developer.android.com/tools/releases/platform-tools)
on a computer with `adb` on your PATH. Run the command for your computer.

**macOS and Linux** — open a terminal and run

```sh
curl -fsSL https://github.com/moukrea/Raccord/releases/latest/download/install.sh | sh
```

**Windows** — open PowerShell and run

```powershell
irm https://github.com/moukrea/Raccord/releases/latest/download/install.ps1 | iex
```

The guide walks you through pairing and asks for the TV's full serial. Press Enter at the
serial prompt to cancel. It installs Raccord, grants broad diagnostic access (`DUMP`) to read
presentation timing, and allows a one-pixel, non-interactive overlay to request a display mode.
Turn debugging off afterwards. [Review the commands or revoke access](GUIDE.md#manual-commands).

**Prefer a download?** Unzip the [complete pack](https://github.com/moukrea/Raccord/releases/latest/download/raccord.zip)
and open `Start.html`. The guide works offline. You can put the `platform-tools` folder next to
the setup scripts. For **copies only**, install [raccord.apk](https://github.com/moukrea/Raccord/releases/latest/download/raccord.apk)
directly on the TV and open **Patched copies**. Copies use a different app identity. A service
may refuse to start, sign in or play. Keep your originals installed.

## First steps

1. Open Raccord. Check the rates under **Display**. If only one rate is listed, there is no
   other mode to request at this resolution.
2. Select **Observe without switching** and play a title for a minute. Reopen Raccord to see
   what it measured. If setup is incomplete, follow **ADB setup and permissions**.
3. Choose **Match frame rate** and play the title again. Check the TV or receiver's signal
   information during playback. A short black screen can occur as the HDMI mode changes.
4. To keep it running after a restart, turn on **Start at boot**.

[Set up a copy](https://moukrea.github.io/Raccord/en/#copies) ·
[Filter Prime offers](https://moukrea.github.io/Raccord/en/#prime) ·
[Troubleshoot a display](https://moukrea.github.io/Raccord/en/#troubleshooting)

## Updates

Select **Update** at the top of the TV screen, read the changes and confirm in Android. The
first time, allow Raccord to install apps. You can also run the same install command or
install the latest APK over your existing version. Use this last option to get the updater
if you have an older version. **Keep Raccord's data** to preserve your TV's copy signing keys.

Under **Settings and updates**, use **Check now** or turn off automatic checks. The updater
contacts GitHub for release information and the APK you choose to download. Playback timing,
app selections and signing keys stay on your TV.

For copies, enable **Turn on alerts** in **Patched copies**. After Google Play updates an
original, choose **Update copy**. When Raccord offers a new patch for the same player version,
choose **Rebuild copy**. This also refreshes the launcher tile. Confirm with the remote.

## Uninstall

Remove any local copies you no longer want first. Stop matching, then uninstall Raccord from
Android settings. The originals stay installed. Removing Raccord or clearing its storage
deletes the local keys used to update copies.

## Questions

**Does this require a particular box?** Raccord uses Android display modes. It has no NVIDIA
dependency. The TV, receiver, cable, firmware and app can all affect the result.

**Can I skip ADB?** Yes for a separate Prime Video or Disney+ copy. Following the original
players needs diagnostic access. Android accessibility events do not provide the frame times
Raccord needs.

**Will this hide every paid title?** The visual filter cannot read your entitlements. It can miss
offers and hide titles you own. Open the Prime tab or a channel you subscribe to, and protect
purchases on Amazon's side.

**Do I need Morphe?** The TV app includes its own local builder. A separate
[Morphe feed](https://github.com/moukrea/Raccord/releases/latest/download/patches-bundle.json)
and [patch bundle](https://github.com/moukrea/Raccord/releases/latest/download/raccord.mpp)
are available for desktop workflows.

## Contributing

See the [build and test guide](CONTRIBUTING.md), [compatibility reports](https://github.com/moukrea/Raccord/issues)
and [security policy](SECURITY.md). Releases include [SHA-256 checksums](https://github.com/moukrea/Raccord/releases/latest/download/SHA256SUMS)
and GitHub build attestations.

Raccord and its Android extension use the [MIT license](LICENSE). The optional Morphe patch
module uses [GPLv3](patches/LICENSE). See [NOTICE](NOTICE) and [patch notices](patches/NOTICE).
