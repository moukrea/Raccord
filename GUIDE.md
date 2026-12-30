# Getting started with Raccord

[Illustrated guide](Start.html) · [Guide en français](docs/fr/index.html) · [Test results](VERIFICATION.md) · [Build from source](CONTRIBUTING.md)

## Choose a player

| What you want | Where to start | Access |
| --- | --- | --- |
| Measure Prime Video, Netflix or Disney+ | Observe without switching | ADB once for DUMP |
| Match the refresh rate with the original apps | Match frame rate | ADB once for DUMP and display over apps |
| Run a separate Prime Video or Disney+ | Patched copies | Android's app installation prompt |
| Hide marked offers in a Prime Video copy | Prime Video · Offers and purchases | Same copy, optional filter |
| Review Raccord updates | Settings and updates | GitHub over HTTPS, then the installation prompt |

There is no fixed rate to set per player. Use the official apps first if you can. A service can
reject a copy at launch, during sign-in or during playback. Netflix always uses the original.

## Set up the official players

1. Unzip the [portable pack](https://github.com/moukrea/Raccord/releases/latest/download/raccord.zip)
   and open `Start.html`. Extract Google's [Platform-Tools](https://developer.android.com/tools/releases/platform-tools)
   next to the assistants. You should have `platform-tools/adb` or `platform-tools/adb.exe`.
2. On the TV, open **Settings → System** or **Device preferences → About**. Select **Build**
   seven times. In **Developer options**, enable USB or wireless debugging. Use a private network
   you trust. Your model may use different names.
3. In the extracted folder, run `bash setup-tv.sh --guide` on macOS or Linux, or
   `.\setup-tv.ps1` in Windows PowerShell. Use a data cable or the IP and port shown by the TV.
   Pairing and connection ports can differ. Accept only your computer's authorization prompt.
4. Type the full serial of the TV marked `device`. The guide installs Raccord and grants the two
   permissions for automatic matching. Turn debugging off. Reopen Raccord and choose
   **Match frame rate**. Enable **Start at boot** if you want to keep matching after a restart.

## Manual commands

Open a terminal in the folder containing `raccord.apk`. Use the full path to `adb` if necessary.
Skip both connection commands for USB. Only run `adb pair` when Android displays a pairing code.

```sh
adb pair IP:PAIRING_PORT
adb connect IP:PORT
adb devices
```

Replace `SERIAL` below with the complete authorized TV identifier. Run the first command to
install or update, the second to observe and the third to allow matching.

```sh
adb -s SERIAL install -r raccord.apk
adb -s SERIAL shell pm grant dev.cadence.companion android.permission.DUMP
adb -s SERIAL shell appops set dev.cadence.companion SYSTEM_ALERT_WINDOW allow
```

With multiple Android users, prefer the assistants. They check the current user, TV features
and serial. Run one of these alternatives in the pack directory.

| Action | macOS or Linux | Windows PowerShell |
| --- | --- | --- |
| Only install or update Raccord | `bash setup-tv.sh SERIAL --install` | `.\setup-tv.ps1 -Serial SERIAL -Mode install` |
| Install and grant diagnostic access | `bash setup-tv.sh SERIAL --observe` | `.\setup-tv.ps1 -Serial SERIAL -Mode observe` |
| Install and grant both permissions | `bash setup-tv.sh SERIAL --auto` | `.\setup-tv.ps1 -Serial SERIAL -Mode auto` |
| Stop Raccord and revoke both grants | `bash setup-tv.sh SERIAL --revoke` | `.\setup-tv.ps1 -Serial SERIAL -Mode revoke` |

The install and observe commands leave any previous grants in place. To reduce access, revoke
first. Do this between videos and after finishing any pending copy or update.

## What Raccord reads

[Diagnostic access](https://developer.android.com/reference/android/Manifest.permission#DUMP)
is broad. Raccord uses SurfaceFlinger layer names and presentation times to estimate frame
rate locally. [Accessibility events](https://developer.android.com/reference/android/view/accessibility/AccessibilityEvent)
can identify window changes but do not expose the per-frame times needed for this.
The visible foreground service stops when you select **Stop matching** or **Stop observing**.

A transparent one-pixel window asks for a compatible mode. It does not take input or focus.
Android may decline a [display preference](https://developer.android.com/reference/android/view/WindowManager.LayoutParams#preferredDisplayModeId).
A protected surface, tunneled video, a menu preview or missing timestamps can prevent a measurement.

## Check the signal

1. Observe a video for a minute, then reopen Raccord. Distinguishing 23.976 from 24 can take time.
   **Last reading** shows the last stable playback measurement in this session. A small preview or
   a missing timestamp can change the live status while the previous reading stays visible.
2. Switch to **Match frame rate** and replay it. Check the TV or receiver's signal information
   during playback. At 25 fps, 50 Hz is a match. At 23.976 fps, 23.976 or 119.88 Hz can work.
   A 24.000 Hz mode is different. An already compatible display needs no switch.
3. Stop playback. Raccord withdraws its preference and the system decides which mode to use.
   For a single-rate display, the current mode stays in place. See [test results](VERIFICATION.md)
   for the distinction between estimated timing, Android requests and an actual HDMI change.

## Build and update a copy

1. Keep the official Android TV version installed from Google Play. Open **Patched copies** and
   select Prime Video or Disney+. Choose **Create copy → Prepare**. Raccord verifies the publisher,
   builds a separate package and signs it with a key in this installation's Android Keystore.
2. If prompted, allow Raccord to install apps. Select **Install copy** and confirm in Android.
   The original keeps its data. The copy has separate storage and may ask you to sign in again.
   Look for the monochrome Raccord mark below the player logo. With an unsupported banner,
   the launcher shows a neutral tile with the player's name.
3. The copy requests display modes in its own window. Its **Frame rate matching** switch works
   independently of the observer for the official apps. You can turn it off and keep the Prime filter.
4. Select **Turn on alerts**. Raccord compares the player and patch versions on the TV.
   Android may delay notifications. After Google Play updates the original, select
   **Update copy → Prepare → Install copy**. For a new patch on the same player version,
   select **Rebuild copy → Prepare → Install copy**. This also refreshes the launcher tile.
5. Keep Raccord installed and preserve its storage so the local signing keys remain available.
   A copy prepared on a different TV or computer uses a different key. Remove a copy only if
   you are happy to lose its data. Uninstalling a copy leaves the original intact.

## Prime Video and purchases

In the official app, start with the Prime tab or select a channel you subscribe to.
In Raccord, open **Prime Video · Offers and purchases → Hide extra offers**. This option applies
to a managed Prime Video copy. The filter recognizes a yellow shopping bag in supported menus.
It does not know what your subscription covers. Offers can slip through and included titles can
be hidden. It cannot stop a purchase, rental or subscription.

Choose **Set up the Amazon PIN** or go to [Amazon parental controls](https://www.primevideo.com/settings/parental-controls).
Set the account PIN, enable purchase restrictions and check that Amazon asks for authorization
on each device. Enter the PIN only on Amazon. Raccord cannot see its value or verify these settings.

## Update Raccord itself

Choose **Settings and updates → Check now**. Review the release notes, allow installation if
needed, and confirm the update in Android. Reopen Raccord. Automatic checks run on launch with
a cooldown and periodically, subject to Android scheduling. You can turn them off.
Only the updater makes network requests from Raccord. The players keep their own network access.

For older builds, install the current signed APK over the existing installation. Avoid deleting
app data. The [release verification commands](SECURITY.md) identify the public signing key.

## Optional Morphe bundle

The Morphe signing fingerprint for this build is `ac4e 6ff9 9788 3c04`.
**Match video frame rate** covers Prime Video and Disney+ for Android TV.
**Hide paid Prime Video offers** is off by default. Desktop copies use the options and signing
identity chosen at build time. [Desktop build instructions](CONTRIBUTING.md#desktop-copies).
