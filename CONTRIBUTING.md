# Contributing to Raccord

Send a pull request to `main`. Use an English [Conventional Commit](https://www.conventionalcommits.org/en/v1.0.0/)
title such as `fix(tv): release the display preference after playback`. Squash merges use this
title in the release notes. For a TV issue, include the app versions, measured frame rate,
signal information before, during and after playback, and whether you used an emulator or hardware.
Exclude account data, raw logs, secrets and third-party APKs.

## Project map

| Path | Responsibility |
| --- | --- |
| `companion/src/main` | UI, diagnostics, mode requests, local copy management and Raccord updates |
| `companion/src/engine` | Original verification, manifest edits, TV tile composition, code and signature checks |
| `shared/src` | Frame timing, stable measurements and compatible display modes |
| `extensions/extension/src` | Playback observer and optional Prime menu filter inside a copy |
| `morphe` | Independently installed Android service for [optional TV patches](morphe/README.md) |
| `patches` | Optional Morphe bundle and index under [GPLv3](patches/LICENSE) |
| `scripts` and `tests` | Build steps, installers and synthetic players |
| `tools` and `.github/workflows` | Documentation, versioning, TV tests and publication |

## Build the TV app

Use Linux with JDK 21, Bash, Python 3.11+, curl, OpenSSL, zip, unzip, Android SDK Platform 35
and Build Tools 36.0.0. Point `ANDROID_HOME` at the SDK. `BUILD_TOOLS` selects a compatible
alternate installation.

```sh
export ANDROID_HOME="$HOME/Android"
scripts/test.sh
scripts/test-setup.sh
TEST_PS=1 scripts/test-setup.sh  # with PowerShell 7
python3 tools/check-translations.py
python3 tools/test_release.py -v
shellcheck -S warning scripts/*.sh tools/*.sh
scripts/companion.sh
```

The result is `companion/build/raccord.apk`. Keep `.work/signing/` private and intact if you
want to upgrade your own development builds. A fresh key cannot update the public APK.
`scripts/copy-deps.py` pins dependencies and verifies checksums. The manager builds without
a Morphe signing key. Keep labels in English and add translations to `companion/src/main/assets/fr.json`.

## Build a test release

Use a fresh checkout with Platform 37.0, FFmpeg with libx264 and Chromium in addition to the
app prerequisites. This script uses disposable keys. It refuses to overwrite a local signing
setup. It prepares the TV fixtures under `out/lab` and the test-signed pack under `dist`.

```sh
python3 -m venv .work/guide
. .work/guide/bin/activate
pip install playwright==1.56.0
python3 -m playwright install chromium --only-shell
H264_ENCODER=libx264 tools/ci-build.sh
```

For an independently signed [Morphe](https://morphe.software/) build, start in a different
fresh checkout. Keep any existing key pair intact. If there is no private key, save the
public release key elsewhere before running `./gradlew :patches:generateSigningKey`. Then run

```sh
./gradlew --no-daemon buildAndroid :patches:generatePatchesList
scripts/companion.sh
scripts/module.sh
python3 scripts/package.py
python3 tools/check-package.py dist
(cd dist && sha256sum --check SHA256SUMS)
```

## Desktop copies

With your own compatible originals, built Morphe bundle and corresponding local keys, run

```sh
scripts/patch-separate.sh /path/to/prime-tv.xapk /path/to/disney-tv.xapk
PRIME_FILTER=1 scripts/patch-separate.sh /path/to/prime-tv.xapk
```

The separate outputs go to `local/separees`. A desktop copy needs the same computer's keys
for later updates. The TV can manage copies signed on that TV. These scripts do not install
anything or connect to a device. Keep the originals installed. No Netflix copy is supported.

## Exercise Android TV

Use CI or a disposable Linux SDK with KVM and the Android emulator. Lab players use real package
names with synthetic media and temporary certificates. Keep them off personal devices.
After `tools/ci-build.sh`, the following commands create and shut down isolated TV AVDs.

```sh
TV_API=30 tools/with-tv.sh tools/check-tv.sh
TV_API=34 tools/with-tv.sh tools/check-tv.sh
TV_API=30 tools/with-tv.sh python3 -u tools/check-copies.py
TV_API=34 tools/with-tv.sh python3 -u tools/check-copies.py
```

With the bundle built, run `scripts/test-startup-dex.sh` to check the frame rate arguments
and playback entry point in both patchers. This uses synthetic method signatures on the
computer. It does not need a device or an account.

For the optional TV integration, `scripts/module.sh --lab` also builds a synthetic patch
from `tests/morphe`. Only the test manager embeds those fixtures. The test applies the patch,
checks a marker in the installed copy, clears the selection and checks the updated code.

The helper uses a private ADB server and checks the emulator name, API and QEMU flag.
The playback suites also exercise the offline self-update fixture. The copy suite updates
a synthetic split player and checks the Android installation prompts. See [test scope](VERIFICATION.md).

## Documentation and artwork

Edit `tools/guide.py` for the bilingual text, `docs/guide.css` for the layout and `docs/guide.js`
for navigation. The four timing comparisons in `docs/motion.js` use a shared clock and canvas.
Run `python3 tools/guide.py`, then `python3 scripts/test-guide.py`.
Keep the guide functional under both GitHub Pages and `file:`. The guide and screenshots live
under `docs/`. The release includes the same pages for offline use.

`tools/capture-tv.py` captures the installed app on a fresh English Android TV 11 test AVD
under `tools/with-tv.sh`. Use `--output DIR` to review new images separately. You can also
run CI manually with **Capture the bilingual guide** enabled and download `guide-captures`
from the run. Review the images before replacing the corresponding files in `docs/screenshots`.
Run `python3 tools/readme-shots.py` to frame those captures and
render the logo assets in Chromium. Use `--brand-only` to skip screenshots or `--fonts` with
fontTools and Brotli to refresh the bundled font formats. Keep publisher graphics private.

## Releases

Each push to `main` runs [Release](https://github.com/moukrea/Raccord/actions/workflows/release.yml).
The largest change since the preceding stable tag determines the next version. A revision
that already has a release is never published twice. If a newer push arrives before publication,
the next run includes all pending commits.

| Commit | Increment |
| --- | --- |
| `feat!:`, `fix(tv)!:` or a `BREAKING CHANGE:` footer | Major |
| `feat:` or `feat(tv):` | Minor |
| Other changes, including documentation | Patch |

Versioning starts at `v0.5.0`, Android code 5 and Morphe 1.2.0. Each release increments the
Android code and applies the same version level to the bundle. Keep the complete tag history.
The workflow stamps its checkout and source archive without committing generated version changes.

```sh
python3 tools/release.py plan --notes /tmp/raccord-notes.md
gh workflow run release.yml --ref main -f try_only=true
```

Pull requests, trial runs and other branches use disposable signatures. After all checks pass,
a separate job on `main` signs the tested binaries using the `release` environment. It uses
`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD` and `MORPHE_SIGNING_KEY`. The workflow
checks the Android certificate and `morphe-signing.pub`, upgrades the previous public APK on
Android TV 11 and 14, then publishes the tag, files, checksums and provenance. A read-only
job downloads and compares every public asset and verifies attestations. Retry only failed
jobs for transient failures. Correct a bad release with a higher version. Never reuse a tag.
