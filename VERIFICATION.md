# What has been tested

**A measured frame rate and an HDMI switch are different results.** Raccord can detect 23.976 fps,
choose a compatible mode and have Android decline the request. The test TVs expose a single
60 Hz mode. Confirm the output using the signal information on the TV or receiver.

## Evidence by player

| Player | Original app | Locally signed copy |
| --- | --- | --- |
| Prime Video | Three 25 fps measurements on guest catalogue previews in an earlier Android 11 test | Guest catalogue opened online. Previews produced 23.976 and 25 fps decoder timestamps. Marked offers were hidden in one menu layout. |
| Netflix | The app ID and synthetic playback are covered. No Netflix stream was tested. | No copy option. Netflix TV 11.0.1 build 19770 stopped after local signing even with unchanged program code. The cause was not established. |
| Disney+ | Reached the privacy screen. No Disney+ stream was tested. | Reached the same screen in an earlier test. |

The initial Prime offline message appeared on both the original and the copy. The emulator
was in airplane mode with no default network. Both reached the guest catalogue when online.
Those historical checks used no subscriber account. They cannot establish current login,
protected playback, picture quality, HDR, Dolby Vision, multichannel audio or hardware support.

## Local build and launcher checks

For the 0.6 artwork, the desktop builder processed the following originals offline. Each
output preserved the native libraries byte for byte. The banner extracted from the rebuilt
base APK matched the local preview. The release includes the Raccord mask, with no service artwork.

| Original Android TV build | APKs | DEX files | Video calls checked | Native libraries |
| --- | ---: | ---: | ---: | ---: |
| Prime Video 6.24.15+v16.0.1.422-allAbis | 20 | 4 | 63 | 6 |
| Disney+ 26.23.1+rc1-2026.12.17 | 20 | 14 | 31 | 5 |

A local Android TV 11 test also ran the Android banner decoder and compositor against the
same two source images. All 320 × 180 pixels for Prime Video and 512 × 288 pixels for Disney+
matched the desktop output. The comparison used an isolated preview activity. It does not
test a particular manufacturer's launcher cache.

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
| Patched playback | Seven generated H.264 clips cover synchronous and asynchronous MediaCodec, boolean release and an explicit surface hint, from 23.976 to 59.94 fps. |
| Prime menu | A synthetic grid checks the hidden marker, the adjacent included title, focus and key behavior. Account entitlements remain unknown. |
| Android TV 11 copies | A separate test manager accepts the synthetic signer only. It creates version 700, notices the updated original and installs 701 over the copy after confirmation. |
| Raccord updater | An offline fixture starts at 0.0.1, displays release notes and exercises the Android confirmation, installation time and restart. |
| Signed upgrade | Before publication, Android TV 11 and 14 install the previous public APK, upgrade to the signed candidate and open the ADB guide. |
| Packaging | The portable archive and source ZIP are checked for consistency, permissions, signatures and unwanted binaries. The distribution job downloads every release asset again. |

[The 0.6.0 trial](https://github.com/moukrea/Raccord/actions/runs/52761605748) installed
its test-signed candidate over an older fixture on [Android TV 11](https://github.com/moukrea/Raccord/actions/runs/52761605748/job/163305770977)
and [Android TV 14](https://github.com/moukrea/Raccord/actions/runs/52761605748/job/163305770934).
Both reported 23.976025, 24 and 25 fps on the synthetic players. The
[copy test](https://github.com/moukrea/Raccord/actions/runs/52761605748/job/163305770923)
updated a locally signed player in place and completed all seven clips.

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
