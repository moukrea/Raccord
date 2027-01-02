# Getting started with Raccord

[Illustrated guide](Start.html) · [Guide en français](docs/fr/index.html) · [Test results](VERIFICATION.md) · [Build from source](CONTRIBUTING.md)

## Choose a player

| What you want | Where to start | Access |
| --- | --- | --- |
| Measure Prime Video, Netflix or Disney+ | Observe without switching | ADB once for DUMP |
| Match the refresh rate with the original apps | Match frame rate | ADB once for DUMP and display over apps |
| Run a separate Prime Video or Disney+ | Prime Video or Disney+ → Create copy | Android's app installation prompt |
| Hide marked offers in a Prime Video copy | Prime Video | Same copy, optional filter |
| Review Raccord updates | Settings and updates | GitHub over HTTPS, then the installation prompt |

The home screen opens on **Prime Video**. Press Down to choose **Netflix** or **Disney+**.
Press OK for that player's page. Each **Include in automatic tracking** switch affects only
the original app. Press Back and then Right to reach the shared display controls.

There is no fixed rate to set per player. Use the official apps first if you can. A service can
reject a copy at launch, during sign-in or during playback. Netflix always uses the original.

## Set up the official players

Open the [illustrated installer](https://moukrea.github.io/Raccord/en/#install) on the
computer. If you have the portable pack, open `Start.html` and select **Installation**.
Leave the guide open so you can switch between the computer and the TV remote.

1. Choose Windows, macOS or Linux. The guide shows how to open the right window and paste
   one line. Use a regular account. Wait for **Raccord · Android TV**.
2. Type **E** and press **Enter**. Choose **1** to install and match automatically. If the
   Google connection tool (ADB) is missing, review the [Android SDK terms](https://developer.android.com/studio/terms).
   Confirm only if you accept. The installer fetches and verifies the archive for this session.
3. Pick up the remote. Press **Home**, open the gear, then **System → About** or
   **Device Preferences → About**. Highlight **Android TV OS build** or **Build** and press
   the centre **OK** button seven times. Stop when the TV says you are a developer.
4. Go back one screen. Scroll to **Developer options**. Choose the option you actually see.
   Keep the TV and computer on the same trusted home network for choices 1 and 2.

| What the TV shows | What to type on the computer |
| --- | --- |
| Network debugging, including SHIELD | **1**. Turn it on and copy the TV’s address and port. |
| Wireless debugging | **2**. Open **Pair device with pairing code**. Enter the pairing address with its port, then the code. Go back to the main wireless debugging screen for the connection address and port. |
| USB debugging and a manufacturer-supported computer connection | **3**. Enable debugging and connect a data cable to the port specified by the manufacturer. |
| This computer already has an authorized, connected ADB session | **4**. Continue to the device list. |

5. Watch for an authorization request on the TV. Accept only the connection you just started.
   Type **R** then **Enter** to refresh the computer list. Choose your TV by number.
   If the device is unfamiliar, press **Enter** on an empty line to cancel.
6. Recheck the device and requested access. Type **1** to confirm. Wait for the message to
   open Raccord, then turn debugging off. Open **Apps → Raccord → Match frame rate**.
   Enable **Start at boot** if you want to keep matching after a restart.

To revoke access, finish any pending install and repeat the guide with **action 4** immediately
after the language choice. The connection menu comes later.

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

1. Keep the official Android TV version installed from Google Play. Choose **Prime Video** or
   **Disney+**. Open **Create copy**. Select **Create copy → Prepare**. Raccord verifies the publisher,
   builds a separate package and signs it with a key in this installation's Android Keystore.
2. If prompted, allow Raccord to install apps. Select **Install copy** and confirm in Android.
   The original keeps its data. The copy has separate storage and may ask you to sign in again.
   Look for the monochrome Raccord mark below the player logo. With an unsupported banner,
   the launcher shows a neutral tile with the player's name.
3. The copy requests display modes in its own window. Its **Frame rate matching** switch works
   independently of the observer for the official apps. You can turn it off and keep the Prime filter.
4. Turn on **Update alerts for this copy** for each copy you want to follow. Raccord compares the player and patch versions on the TV.
   Android may delay notifications. After Google Play updates the original, select
   **Update copy → Prepare → Install copy**. For a new patch on the same player version,
   select **Rebuild copy → Prepare → Install copy**. This also refreshes the launcher tile.
5. Keep Raccord installed and preserve its storage so the local signing keys remain available.
   A copy prepared on a different TV or computer uses a different key. Remove a copy only if
   you are happy to lose its data. Uninstalling a copy leaves the original intact.

## Choose extra patches on the TV

1. Select **Prime Video** or **Disney+**. Choose **Morphe sources and patches →
   Install patch module**. Confirm in Android. This optional app has no tile of its own.
2. Choose **TV Stream Patches**, **Add from GitHub** (a public `owner/repository`) or
   **Import a .mpp file**. Only open a signed bundle from an author you trust. Check the
   signing fingerprint before choosing **Trust and list**. Even listing loads code.
3. Review the compatible entries. Select a patch, then **Save selection**. Its code will
   run with access to the copy's permissions and data. Nothing is selected automatically.
4. Choose **Back** to return to the app page. Create or update the copy and confirm installation.
   To undo, select **Clear selection**, then rebuild and install that copy again.
5. After updating Raccord, look for **Update patch module** on the player's page or in
   **Copy and updates**. Confirm the download and installation, then press Back. Your saved
   patches remain selected. To build without them, cancel the download and choose **Clear
   selection**. Third-party bundles are fetched only on request. See [module details](morphe/README.md).

## Before the first frame

The official observer sees timing only after frames start arriving. With Prime Video and Disney+
it skips changes that would interrupt HDMI. When Prime uses the same full-screen window for a
preview and a film, the observer reports timing only. Use a copy to prepare the display earlier.

1. If your copy predates this update, choose the app on the home screen. Select
   **Update copy → Rebuild copy → Prepare → Install copy**.
   Keep the same installation of Raccord to preserve its signing key.
2. Turn on **Frame rate matching** for this copy. Open the tile with the
   white mark and start an included title. Wait through the brief black screen.
3. **Disney+** can return briefly to details and open its full-screen player again. Give it
   a few seconds. Back cancels the transition.
4. **Prime Video** can return to the title. Wait for the message, then press **Play** or
   **Resume** once more. Moving away or waiting about half a minute releases the mode.

If Android already has a suitable refresh rate, playback continues directly. On unsupported
layouts, unknown rates or missing display modes the app may keep its current setting.
If playback fails, switch off matching for that copy and test the original.

### Optional auto-resume on Prime Video

1. Set up [Amazon purchase restrictions](https://www.primevideo.com/settings/parental-controls)
   first. A visual check can make a mistake. Leave auto-resume off on a shared TV if in doubt.
2. Rebuild your Prime copy if Raccord offers a patch update. Open **Prime Video → Auto-resume
   after switch**, read the warning and choose **Enable**. The offer filter is independent.
3. Reopen the tile with the white Raccord mark. On a title page, let the menu settle. Briefly
   press **OK** on the white ▶ button above the blue check. Look for **Included with Prime**
   or **Included with Amazon Prime**. Both French equivalents are supported too.
   On episode pages, leave **Resume** selected above the separate ad-free offer.
4. If the screen switches, leave the remote alone. An arrow cancels. Once the mode is stable,
   the copy checks the menu again. It can repeat OK once if the same title, button, blue check
   and inclusion label are still visible. If prompted, check the selection and press OK yourself.

Auto-resume is experimental and off by default. Only supported English and French layouts qualify.
It uses the menu in memory on your TV. No image is saved or sent. It cannot check your subscription.
Turn it off in the same menu and reopen the copy to return to manual confirmation.

## Prime Video and purchases

In the official app, start with the Prime tab or select a channel you subscribe to.
In Raccord, open **Prime Video → Hide extra offers**. This option applies
to a managed Prime Video copy. The filter hides Subscriptions, Store and recognized channel
shortcuts between Prime and Subscriptions, including free channels. It looks for the yellow
shopping bag in supported rows and search results. Recognized offers leave no replacement
card. Nearby titles move into the space, and the first shelf moves up in place of a paid
banner. On episode pages, it hides the separate ad-free offer when it recognizes the button.

Use the remote's arrows to move between the remaining tabs and titles. Raccord waits for
a visible selection before accepting OK. A burst of presses can move fewer places than you
expect. Let the selection settle, then press OK once. Press Back to leave a page.
It does not know what your subscription covers. Offers can slip through and included titles can
be hidden. It cannot stop a purchase, rental or subscription.

Open **Tabs and start page** to show or hide Home, Movies, TV shows, Sports, Live TV, Prime
or Subscriptions. To keep channel shortcuts while hiding Subscriptions, turn off the offer
filter and hide just that tab. Hiding Home
or your current start page asks which visible tab to open instead. Cancel leaves it in place.
Reopen the copy after editing. Use **Restore all tabs** to undo your choices. The filter
continues to hide Subscriptions and Store while enabled.

Choose **Set up the Amazon PIN** or go to [Amazon parental controls](https://www.primevideo.com/settings/parental-controls).
Set the account PIN, enable purchase restrictions and check that Amazon asks for authorization
on each device. Enter the PIN only on Amazon. Raccord cannot see its value or verify these settings.

## Update Raccord itself

Choose **Settings and updates → Check now**. Review the release notes, allow installation if
needed, and confirm the update in Android. Reopen Raccord. Automatic checks run on launch with
a cooldown and periodically, subject to Android scheduling. You can turn them off.
Raccord also contacts GitHub when you request a module or bundle download. The players have their own network access.

For older builds, install the current signed APK over the existing installation. Avoid deleting
app data. The [release verification commands](SECURITY.md) identify the public signing key.

## Optional desktop Morphe bundle

The Morphe signing fingerprint for this build is `ac4e 6ff9 9788 3c04`.
**Match video frame rate** covers Prime Video and Disney+ for Android TV.
**Hide paid Prime Video offers** is off by default. Desktop copies use the options and signing
identity chosen at build time. [Desktop build instructions](CONTRIBUTING.md#desktop-copies).
