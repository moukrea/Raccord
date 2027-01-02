# Raccord patch module for Android TV

This optional Android application integrates [Morphe Patcher 2.9.2](https://github.com/MorpheApp/morphe-patcher/tree/v2.9.2)
in Raccord. It is an independent distribution by the Raccord project. The upstream Morphe team
does not publish this app. See the [GPLv3 license](LICENSE), [additional terms](NOTICE)
and [component notices](notices/components.txt).

## On the TV

In Raccord, select **Prime Video** or **Disney+**, then **Morphe sources and patches**.
Choose **Install patch module** and confirm in Android. The module has no launcher activity.
Update it from the same screen when Raccord changes version. If installing from a release
manually, use `raccord.apk` and `raccord-morphe.apk` from the same release. The service
requires the same signing certificate, version name and version code as the manager.

Read the [source and installation guide](https://moukrea.github.io/Raccord/en/#patches).
Only approve trusted authors. Listing options loads third-party code into the service.
Installing a copy runs the selected code with the player's permissions and data.
No third-party patch bundle or player is included in this module.

## How it works

The service runs under its own Android user ID. It requests no Android permissions and accepts
only the signature-protected Raccord protocol. The manager sends read-only file descriptors
for the selected bundles and, at build time, the verified base APK. The service checks bundle
signatures, loads selected code in a worker process and gives the manager a read-only result.
Only changed DEX files can be used. The manager keeps the original resources, native libraries
and split files as inputs to its own rebuild. Signing stays in the manager.

Use signed, Android-ready Morphe bundles with a DEX payload, a compatible Patcher version and
explicit TV player targets. A Disney+ target must declare TV because the phone package has the
same name. The service filters target versions, platform, architecture, SDK, original signer
when specified and dependencies. Required options need usable defaults. Resource patches and
changes to the manifest are unsupported. Compatibility metadata cannot guarantee successful
execution or playback. Netflix uses the original app only.

The optional [TV Stream Patches 1.3.2](https://github.com/semicoloncolonel/tv-stream-patches/releases/tag/v1.3.2)
shortcut pins both the file and publisher key. The signing fingerprint is `4c2b a5d2 28d4 532f`.
This third-party project has its own authors and license.

## Build and source

Start from [Raccord's sources](https://github.com/moukrea/Raccord/releases/latest/download/raccord-sources.zip).
The matching archive is attached to each release. In the extracted `raccord` directory,
follow [the Android prerequisites](https://github.com/moukrea/Raccord/blob/main/CONTRIBUTING.md#build-the-tv-app).
Run these commands in the same checkout.

```sh
scripts/companion.sh
scripts/module.sh
```

The two local APKs in `companion/build` and `morphe/build` share a development certificate.
The module has its own Gradle build. [dependencies.txt](dependencies.txt) lists the exact
version and SHA-256 of every runtime input. The build downloads and checks each artifact.
The source archive includes the unchanged GPL runtime sources and build scripts under
`upstream/morphe-patcher-2.9.2`, from upstream revision
[f6c415d](https://github.com/MorpheApp/morphe-patcher/tree/f6c415db98aebf577727fbfb51b9ca3dd55e0490).

Runtime sources are available from [ARSCLib](https://github.com/MorpheApp/ARSCLib/tree/07bc67108b),
[smali](https://github.com/MorpheApp/smali/tree/a68ae1212f), [apksig](https://dl.google.com/dl/android/maven2/com/android/tools/build/apksig/9.1.1/apksig-9.1.1-sources.jar),
[apkzlib](https://dl.google.com/dl/android/maven2/com/android/tools/build/apkzlib/9.1.1/apkzlib-9.1.1-sources.jar),
[Guava](https://github.com/google/guava/tree/v33.5.0), [ANTLR](https://repo.maven.apache.org/maven2/org/antlr/antlr-runtime/3.5.2/antlr-runtime-3.5.2-sources.jar),
[Bouncy Castle](https://repo.maven.apache.org/maven2/org/bouncycastle/), [Kotlin](https://github.com/JetBrains/kotlin/tree/v2.4.21)
and [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines/tree/1.10.2).
Library notices are included under `assets/notices` in the module APK.
