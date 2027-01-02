# What has been tested

**A measured frame rate and an HDMI switch are different results.** Raccord can detect 23.976 fps,
choose a compatible mode and have Android decline the request. The emulators expose a single
60 Hz mode. The hardware checks below use the active display mode reported by Android.
The TV or receiver's signal information provides an independent check.

## Playback on hardware

Short playback tests on a Shield TV Pro running Android TV 11 used signed-in TV copies and
included episodes. The menu was at 60 Hz. Both streams reported 23.97 fps in early metadata.
Changing mode after startup interrupted Prime Video with an HDMI message and returned Disney+
to the title page. The following results were observed on development builds of the early
startup patch. The frame rate is chosen from modes at the current resolution.

| Player | Observed on this setup |
| --- | --- |
| Disney+ 26.23.1+rc1-2026.12.17 | One press. The first player closed. Android reported 23.976 Hz before the replacement received the playback request. Decoder configuration followed about 4 seconds after the new mode appeared. Playback started about 10 seconds after selection and continued until paused after 19 seconds. Back restored 60 Hz. |
| Prime Video 6.24.15+v16.0.1.422-allAbis | The first decoder closed and the session went idle before the display request. A second press on Resume at 23.976 Hz started playback. It continued until paused after about 21 seconds. Leaving the player restored 60 Hz. |

On the same Prime version, a later development build tested the optional second selection
on a French episode page. The selected button was above an ad-free subscription offer,
with a blue check and “Inclus avec Amazon Prime” below it. Four runs used one
remote press each. The app closed the first attempt, requested 3840 × 2160 at 24 Hz, and
checked the menu again after the mode settled. Android reported the active 24 Hz mode
before the second buffering phase in all four runs.

| Run | 24 Hz observed | Playing | Position advanced before pause | After Back |
| --- | --- | --- | --- | --- |
| First | 3.3 s | 9.3 s | 19.5 s | 60 Hz |
| Second | 4.6 s | 10.5 s | 20.4 s | 60 Hz |
| Without diagnostic logging | 3.9 s | 9.7 s | 20.2 s | 60 Hz |
| With late buffering checks | 4.0 s | 10.1 s | 20.2 s | 60 Hz |

Times are sampled from the remote command. These checks cover the Android display mode
and playback session. They cannot measure individual frame intervals at the panel.
Pressing Left during preparation cancelled a separate run. The player stayed idle at 60 Hz.
When the button could not be verified, the request expired after about 32 seconds.

With the earlier filter, the French menu hid the Subscriptions tab, an extra channel shortcut,
the Store link and a separate ad-free offer below Resume. In a search, the first paid
result and its details were covered. Moving right revealed an included title and its
blue check. The Sports test covered five paid cards in one row, including the partially
visible caption on the right. The filter cannot prevent purchases.

A 23.976 fps Prime preview stayed at 60 Hz. A separate Live TV navigation test showed why
full-window bounds and buffering alone are insufficient. The copy now also requires a recent
selection. The official observer cannot see that press and only measures on ambiguous Ignite
surfaces. Disney+ catalogue surfaces are excluded. The observer skips disruptive mode
changes for both services once playback has started.

Other checks included an alternate start page and a trial banner. Some promotions can
appear before the next menu scan. Offers without a recognized marker and changes in
layout can defeat the filter. It has no access to the account's entitlements.

These are short checks of particular versions on one HDMI chain. They do not establish
support for other players, devices, titles, live streams, HDR, audio formats or episode
transitions. No subscriber data, screenshots of these accounts or third-party APKs are
included in the test fixtures.

## Prime menu on Android TV

A development build on the same Shield TV Pro moved the first shelf into the space
left by a recognized promotion. The visible tabs were Home, Movies, TV shows and
Prime. Repeated left and right presses crossed Sports and Live TV. In the side menu,
Down reached Settings and Up returned to My Stuff without landing on Store.

The device test also exposed an incomplete Prime logo and a dark strip over a
moving preview. The follow-up emulator test checks the logo, transparency and
original menu restoration. It uses synthetic artwork and interleaves direction
changes with OK and Enter. The test records the actual Android display output
and which selections reached the fixture. The filter uses the visible menu layout.
It cannot guarantee that a new layout, a changed badge or a late frame will be recognized.

## Updating a Prime copy with saved patches

An offline Android 11 emulator with a 720p TV profile installed the signed 0.8.1
app and module, then built a copy of Prime Video 6.24.15 with the optional
**Force highest quality** patch from TV Stream Patches 1.3.2. Updating to the
signed 0.9.0 app and module preserved the patch selection, update alerts, all
seven tab settings, start page, offer filter, frame rate matching and auto-resume.
Android retained the original install dates of Raccord, Prime Video and the rebuilt
copy. The test did not use an account or evaluate streaming quality.

## Prime auto-resume on an emulator

Earlier [Android TV 11](https://github.com/moukrea/Raccord/actions/runs/52928415432/job/163866812886)
and [Android TV 14](https://github.com/moukrea/Raccord/actions/runs/52928415432/job/163866812959)
emulators tested auto-resume with synthetic menu artwork, an Android menu surface and a
simulated mode list. The copy issued one selection after the mode settled on the same
included episode in English and in French with the offer filter enabled. A changed episode
or a disabled option required manual input. An arrow cancelled the retry and released the mode.
Host tests also reject similar channel and offer labels, stale frames and long presses.
An independent window test kept a one-pixel overlay across two activities of the test app.
On the Shield the overlay held 23.976 Hz for about 3.3 seconds across the transition.
The test restored the original overlay permission. The Prime and Disney+ copies do not
need this permission. A single-mode emulator cannot verify HDMI continuity.

## Earlier guest and emulator checks

| Player | Original app | Locally signed copy |
| --- | --- | --- |
| Prime Video | Raccord 0.6.0 estimated 25 fps on a full-size guest preview. Smaller previews at 25 and 30 fps were ignored. | Guest previews produced 23.976 and 25 fps decoder timestamps. Marked offers were hidden in a supported menu layout. |
| Netflix | The app ID and synthetic playback are covered. No Netflix stream was tested. | No copy option. Netflix TV 11.0.1 build 19770 stopped after local signing even with unchanged program code. The cause was not established. |
| Disney+ | Reached the privacy screen. No Disney+ stream was tested in the official app. | The 0.6.0 copy reached the privacy screen. |

The initial Prime offline message appeared on both the original and the copy. The emulator
was in airplane mode with no default network. Both reached the guest catalogue when online.
These guest checks used no subscriber account. They cannot establish current login,
protected playback, picture quality, HDR, Dolby Vision, multichannel audio or hardware support.

In a follow-up check on the Prime Video build below, the app kept a full-size, idle
preview surface behind a catalogue row. The revised filter covered marked cards and
left the unmarked title between them visible. The guest catalogue also showed shopping bags
on some Prime titles while signed out. The filter cannot determine what a specific
account includes or prevent a purchase.

## Extra TV patches

On an isolated Android 11 emulator with ARM translation, Raccord fetched or imported
[TV Stream Patches 1.3.2](https://github.com/semicoloncolonel/tv-stream-patches/releases/tag/v1.3.2)
for the TV builds listed below. Both rebuilt copies retained all 20 APKs. The originals
stayed installed. The Prime Video copy with **Force highest quality** reached its sign-in
screen on a fresh install. The Disney+ copy with **Skip launch video** and **Hide rating prompt**
reached its privacy screen. Clearing the Prime selection and rebuilding left the Disney+
selections in place. These are installation and launch checks. Neither account playback
quality nor suppression of a later rating request was verified.

## Local build and launcher checks

The 0.8 copy builder processed both originals offline. All 40 APKs passed signature
verification. Each output preserved the native libraries byte for byte. The banner extracted
from the rebuilt base APK matched the local preview. The release includes the Raccord mask,
with no service artwork.

| Original Android TV build | APKs | DEX files | Video calls checked | Native libraries |
| --- | ---: | ---: | ---: | ---: |
| Prime Video 6.24.15+v16.0.1.422-allAbis | 20 | 4 | 71 | 6 |
| Disney+ 26.23.1+rc1-2026.12.17 | 20 | 16 | 36 | 5 |

An isolated Android 11 emulator used a 720p TV device profile and a Google APIs x86
image with ARM translation. Raccord 0.5.1 built and installed both copies. After a signed
upgrade to 0.6.0, the TV kept the Prime filter, update alerts and the choice to disable
frame rate matching for Disney+. Rebuilding preserved each copy’s signing certificate,
Android user ID and first installation time. Both originals stayed installed and unchanged.

A local launcher check resolved the four Leanback activities and read their banners
through Android’s package manager. Both copies kept the original app names and showed
the white Raccord mark. Every pixel matched the desktop output at 320 × 180 for Prime
Video and 512 × 288 for Disney+. This checks the resources returned by Android.
A manufacturer’s launcher can cache older images.

The public tile tests use synthetic light and dark banners, including a tall mark, an
unrecognized layout and a square icon. They check centering, aspect ratio, clearance and
monochrome compositing. Launchers may cache previous artwork or show the app icon instead
of the TV banner.

## Repeatable checks

[Actions](https://github.com/moukrea/Raccord/actions) builds synthetic players and video clips.
No commercial app or streaming account is used by CI. Each run records the results for that
commit. See [the build guide](CONTRIBUTING.md) to repeat the checks.

| Test | What it establishes |
| --- | --- |
| Android TV 11 and 14 playback | One observer follows three synthetic players in sequence at 23.976, 24 and 25 fps, then releases its request. |
| Window lifecycle | A real window with simulated available modes exercises selection at the same resolution, pause and withdrawal. |
| Early playback | Synthetic players exercise a full-window preview, manual and automatic Prime selection, a changed episode and the one-time Disney+ player restart. A separate DEX test verifies the exact frame rate arguments and the launch call in both patchers. |
| Patched playback | Seven generated H.264 clips cover synchronous and asynchronous MediaCodec, boolean release and an explicit surface hint, from 23.976 to 59.94 fps. |
| Prime menu | A synthetic grid checks removal, compaction, adjacent titles, navigation and secure windows. Without a menu rail, a retained full-size player must be idle and two markers must align. An autoplay preview can keep an already visible menu while the rail remains on screen. Selecting a programme or losing the rail suspends that preview check. |
| Android TV 11 and 14 copies | A separate test manager accepts the synthetic signer only. It checks the start page chooser, independent patch and notification settings, the Netflix page, and the upgrade from 700 to 701 after confirmation. |
| Optional module | A synthetic signed bundle exercises install confirmation, rejected checksum, explicit trust, package and version filtering, a DEX marker in the installed copy and removal on rebuild. |
| Getting started | Offline English and French navigation at four widths, installer choices, clipboard fallback and timing comparisons for judder, micro-stutters, uneven pacing and a matched control. |
| Raccord updater | An offline fixture starts at 0.0.1, displays release notes and exercises the Android confirmation, installation time and restart. |
| Signed upgrade | Before publication, Android TV 11 and 14 install the previous public APK, upgrade to the signed candidate and open the ADB guide. Both install the matching optional module. |
| Packaging | The portable archive and source ZIP are checked for consistency, permissions, signatures and unwanted binaries. The distribution job downloads every release asset again. |

[The 0.6.0 trial](https://github.com/moukrea/Raccord/actions/runs/52761605748) installed
its test-signed candidate over an older fixture on [Android TV 11](https://github.com/moukrea/Raccord/actions/runs/52761605748/job/163305770977)
and [Android TV 14](https://github.com/moukrea/Raccord/actions/runs/52761605748/job/163305770934).
Both reported 23.976025, 24 and 25 fps on the synthetic players. The
[copy test](https://github.com/moukrea/Raccord/actions/runs/52761605748/job/163305770923)
updated a locally signed player in place and completed all seven clips.

The [0.6.0 release checks](https://github.com/moukrea/Raccord/actions/runs/52763792758)
also upgraded the signed 0.5.1 APK to 0.6.0 on Android TV 11 and 14.
Earlier runs include [Android TV 14 playback](https://github.com/moukrea/Raccord/actions/runs/52739395856/job/163230186394)
and [the 0.5.1 signed upgrade](https://github.com/moukrea/Raccord/actions/runs/52751193605).
Some Android 14 devices expose both a container and a BLAST rendering layer for one video.
The observer groups related surfaces before deciding whether the measurement is ambiguous.

## How accurate is the estimate?

`DisplayTimingTests` simulates 265 timing sequences per case at six display rates from 50 to
120 Hz. Ambiguous results deliberately remain unresolved.

| Timing data | Correct at the end | Unresolved | Incorrect |
| --- | ---: | ---: | ---: |
| Actual presentation rounded to screen refreshes | 245 | 20 | 0 |
| Same, with 1.5% random frame loss | 185 | 80 | 0 |
| Desired presentation timestamps also available | 265 | 0 | 0 |

These are fixture results. The [Android frame tracker](https://android.googlesource.com/platform/frameworks/native/+/refs/tags/android-11.0.0_r48/services/surfaceflinger/FrameTracker.cpp)
can expose several times per frame. Actual player behavior, protected surfaces and manufacturer
changes can make these unavailable. The 23.976 versus 24 distinction can take tens of seconds.
Long full-screen previews and ads can look like playback.

## Check your own TV

Use [Observe without switching](GUIDE.md#check-the-signal) for a minute, then repeat with
matching enabled. Record the input resolution and frequency before, during and after playback.
Include the player version and whether an HDMI receiver was in the path. Share only anonymized
results in a [compatibility report](https://github.com/moukrea/Raccord/issues/new/choose).
