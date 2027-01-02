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

**Does the scenery hitch during a slow pan?** Raccord measures the video as it plays and
asks Android for a refresh rate that gives each frame equal time. When playback stops, it
releases the request. Pick a symptom to compare the two tracks in the interactive demo.

| What you notice | One possible cause |
| --- | --- |
| [Judder](https://moukrea.github.io/Raccord/en/#demo-judder) · a pan seems to speed up and slow down | At 24 fps on 60 Hz, one frame lasts three refreshes, the next lasts two. |
| [Micro-stutters](https://moukrea.github.io/Raccord/en/#demo-micro) · a single hitch every so often | A 23.976 fps film on 24 Hz can repeat a frame about every 42 seconds. |
| [Uneven frame pacing](https://moukrea.github.io/Raccord/en/#demo-pacing) · credits scroll in uneven steps | At 25 fps on 60 Hz, five frames share twelve refreshes. At 50 Hz each lasts exactly two. |

Matching can help with these timing mismatches. Network stalls, decoding delays and motion
already present in the film have other causes.

- **Keep the official apps.** After a one-time guided setup, Raccord can measure frame times
  for Prime Video, Netflix and Disney+. Only Netflix uses this route for an HDMI resync.
  When Prime previews and programmes look identical to Android, Raccord only measures.
- **Follow each video.** A film at 23.976 fps, a 24 fps episode and a 25 fps broadcast can use
  different modes at the same resolution. [See how the timing works](https://moukrea.github.io/Raccord/en/#demo).
- **Check before switching.** Observe a title without changing the display. Reopen Raccord to see
  the last measurement. Android and your HDMI equipment decide which modes actually work.
- **Prepare the screen before playback.** Build a [separate copy](https://moukrea.github.io/Raccord/en/#copies)
  of Prime Video or Disney+ on the TV without ADB. A supported Disney+ player reopens automatically.
  In Prime Video, select **Play** or **Resume** again when prompted. The optional
  [auto-resume check](https://moukrea.github.io/Raccord/en/#copies) can repeat OK once on the same
  included title. It is experimental and off by default.
  Look for the small white Raccord mark under the player's logo. Netflix uses the original only.
- **Choose your Prime menu.** Hide individual tabs and pick the opening page when hiding Home.
  The experimental [offer filter](https://moukrea.github.io/Raccord/en/#prime) hides Subscriptions,
  Store and recognized channel shortcuts. It moves the remaining titles together and brings
  the first row up when it recognizes a paid banner. Some offers can still appear.
  Use [Amazon purchase restrictions](https://www.primevideo.com/settings/parental-controls)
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

**[Follow the step-by-step guide](https://moukrea.github.io/Raccord/en/#install)** to keep all
three official players. Grab the remote, leave the TV on and open the guide on your computer.
Choose Windows, macOS or Linux. It shows where to click, what to paste and which TV screen to
look for. With your consent the installer can fetch Google's connection tool (ADB).
You can also start the installer directly with one of these commands.

**macOS and Linux** — open a terminal and run

```sh
curl -fsSL https://github.com/moukrea/Raccord/releases/latest/download/install.sh | sh
```

**Windows** — open PowerShell and run

```powershell
irm https://github.com/moukrea/Raccord/releases/latest/download/install.ps1 | iex
```

Type **E** and press **Enter**. Choose **1** to install and match automatically. Follow the
prompts on the TV and computer. Pick your TV by number and check the model before confirming.
This installs Raccord, grants broad diagnostic access to read frame times and allows a
transparent one-pixel overlay to request a display mode. Turn debugging off afterwards.
To revoke both permissions, run the installer again and choose action **4**.
[Review the commands](GUIDE.md#manual-commands).

**For copies without ADB**, install [raccord.apk](https://github.com/moukrea/Raccord/releases/latest/download/raccord.apk)
on the TV and follow the [Prime Video and Disney+ instructions](https://moukrea.github.io/Raccord/en/#copies).
Keep your originals. A service may refuse to start, sign in or play with a copy.

**Already using a copy?** Update Raccord and open the player's page. If you see **Update
patch module**, choose it, confirm the download and installation, then press Back.
Your saved sources and selections stay in place. To apply a new built-in patch, choose
**Update copy → Rebuild copy → Prepare → Install copy**. Updating Raccord alone leaves the
previous code in the copy.

**For offline instructions**, extract the [complete pack](https://github.com/moukrea/Raccord/releases/latest/download/raccord.zip)
and open `Start.html`.

## First steps

1. Choose **Prime Video**, **Netflix** or **Disney+** to open the player or change its settings.
   Each page controls tracking for that official app. Prime Video and Disney+ also have their
   own copy, patch sources and update alerts. Press Back to return to the display controls.
2. Select **Observe without switching** and play a title for a minute. Reopen Raccord to see
   what it measured. If setup is incomplete, follow **ADB setup and permissions**.
3. Choose **Match frame rate** and play the title again. Check the TV or receiver's signal
   information during playback. A short black screen can occur as the HDMI mode changes.
4. To keep it running after a restart, turn on **Start at boot**.

[Set up a copy](https://moukrea.github.io/Raccord/en/#copies) ·
[Filter Prime offers](https://moukrea.github.io/Raccord/en/#prime) ·
[Troubleshoot a display](https://moukrea.github.io/Raccord/en/#troubleshooting)

## Optional Morphe patches

Choose **Prime Video** or **Disney+**, then **Morphe sources and patches**. Install the
module offered by Raccord. Browse **TV Stream Patches**, add a GitHub repository or open a
signed `.mpp` file. Check the author before accepting. Added code runs with the player's
permissions. Each selection applies to one player when you rebuild and install its copy.
[Choose or remove a patch](https://moukrea.github.io/Raccord/en/#patches).

## Updates

Select **Update** at the top of the TV screen, read the changes and confirm in Android. The
first time, allow Raccord to install apps. You can also run the same install command or
install the latest APK over your existing version. Use this last option to get the updater
if you have an older version. **Keep Raccord's data** to preserve your TV's copy signing keys.

Under **Settings and updates**, use **Check now** or turn off automatic checks. The updater
contacts GitHub for release information and the APK you choose to download. Playback timing,
app selections and signing keys stay on your TV.

To receive updates for one copy, choose the player, open **Manage copy and updates** and turn
on **Update alerts for this copy**. After Google Play updates the original, choose **Update copy**.
When Raccord offers a new patch for the same player version,
choose **Rebuild copy**. This also refreshes the launcher tile. Confirm with the remote.

## Uninstall

Remove unwanted copies and the optional Morphe module. Stop matching, then uninstall Raccord from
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

Raccord and its Android extension use the [MIT license](LICENSE). The optional [patch bundle](patches/LICENSE)
and [Morphe TV module](morphe/README.md) use GPLv3. See [NOTICE](NOTICE).
