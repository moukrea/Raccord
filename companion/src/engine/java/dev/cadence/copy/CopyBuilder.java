package dev.cadence.copy;

import static dev.cadence.copy.Words.tr;

import com.android.apksig.ApkSigner;
import com.android.apksig.ApkVerifier;

import java.io.File;
import java.io.IOException;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.zip.ZipFile;

/** Offline, single-purpose copy builder. Every part is checked before any transformation. */
public final class CopyBuilder {
    /** Bump only for changes to the installed copy, independent of the manager's own version. */
    public static final int PATCH_REVISION = 7;

    // Revision 7 adds an optional Prime control. Existing Disney+ players need no rebuild.
    public static int requiredRevision(PlayerApp app) {
        return app == PlayerApp.DISNEY ? 6 : PATCH_REVISION;
    }
    public static final String EXTRAS_MARKER = "dev.cadence.tv.extraPatches";

    public interface ExtraPatches {
        String identity();
        void apply(File verifiedBase, File output) throws Exception;
    }
    public static final String PATCH_MARKER = "dev.cadence.tv.patchRevision";

    private CopyBuilder() {}

    /** The caller supplies native image decoders for Android or desktop Java. */
    public interface Banner {
        byte[] compose(byte[] original) throws IOException;
    }

    public interface Progress {
        void step(String text);
    }

    public static final class Result {
        public final List<File> files;
        public final long version;
        public final int hooks;
        public final String signer;

        Result(List<File> files, long version, int hooks, String signer) {
            this.files = Collections.unmodifiableList(files);
            this.version = version;
            this.hooks = hooks;
            this.signer = signer;
        }
    }

    private static void verify(File file, String signer) throws Exception {
        ApkVerifier.Result result = new ApkVerifier.Builder(file).setMinCheckedPlatformVersion(26).build().verify();
        List<X509Certificate> certs = result.getSignerCertificates();
        if (!result.isVerified() || certs.size() != 1 ||
                !signer.equals(PlayerApp.fingerprint(certs.get(0).getEncoded()))) {
            throw new IOException(tr("Missing, invalid or unknown signature. Keep the official version."));
        }
    }

    /** A settings change can kill the entire process on Android TV. Recover the private cache only. */
    public static Result recover(File folder, int parts, long version, int hooks, String signer) throws IOException {
        if (parts < 1 || parts > 128 || version < 0 || hooks < 1 || signer == null || signer.length() != 64) {
            throw new IOException(tr("Incomplete copy."));
        }
        List<File> files = new ArrayList<>();
        for (int i = 0; i < parts; i++) {
            File part = new File(folder, i == 0 ? "base.apk" : "part" + i + ".apk");
            if (!part.isFile() || !part.canRead() || part.length() < 1) throw new IOException(tr("The prepared copy expired."));
            files.add(part);
        }
        return new Result(files, version, hooks, signer);
    }

    /** Called again before writing a PackageInstaller session, including after process death. */
    public static void verifyReady(PlayerApp app, Result result) throws Exception {
        for (File file : result.files) {
            verify(file, result.signer);
            try (ZipFile apk = new ZipFile(file)) {
                com.reandroid.arsc.chunk.xml.AndroidManifestBlock m = ManifestEditor.read(apk);
                if (!app.copy.equals(m.getPackageName()) || result.version != ManifestEditor.code(m)) {
                    throw new IOException(tr("The copy’s package or version changed."));
                }
            }
        }
    }

    public static Result build(PlayerApp app, List<File> sources, File folder,
                               Banner tile, byte[] extension, PrivateKey key,
                               X509Certificate cert, Progress progress) throws Exception {
        return build(app, sources, folder, tile, extension, key, cert, progress, null);
    }

    public static Result build(PlayerApp app, List<File> sources, File folder,
                               Banner tile, byte[] extension, PrivateKey key,
                               X509Certificate cert, Progress progress, ExtraPatches extras) throws Exception {
        if (sources.isEmpty() || sources.size() > 128) throw new IOException(tr("Unsupported number of APKs."));
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException(tr("Folder unavailable."));
        String[] old = folder.list();
        if (old == null || old.length != 0) throw new IOException(tr("The working folder is in use."));
        long total = 0;
        for (File source : sources) {
            if (!source.isFile() || !source.canRead()) {
                throw new IOException(tr("Could not read the installed app. Try the ADB setup."));
            }
            total += source.length();
        }
        long needed = (extras == null ? 3 : 8) * total + (64L << 20);
        if (folder.getUsableSpace() < needed) {
            throw new IOException(tr("Not enough free space. Allow ") + (needed / 1048576 + 1) + tr(" MiB."));
        }
        String fingerprint = PlayerApp.fingerprint(cert.getEncoded());
        if (fingerprint.equals(app.publisher)) throw new IOException(tr("Invalid copy identity."));
        int n = 0;
        for (File file : sources) {
            VideoDex.active();
            progress.step(tr("Checking original · ") + (++n) + " / " + sources.size());
            verify(file, app.publisher);
        }
        ApkSigner.SignerConfig identity = new ApkSigner.SignerConfig.Builder("CADENCE", key,
                Collections.singletonList(cert)).build();
        Objects.requireNonNull(extension);
        Objects.requireNonNull(tile);
        CopyArchive archive = new CopyArchive(app, tile, extension, progress, extras == null ? "" : extras.identity());
        File patched = new File(folder, "morphe.tmp");
        if (extras != null) {
            progress.step(tr("Applying selected Morphe patches"));
            extras.apply(sources.get(0), patched);
            VideoDex.active();
            PatchOutput.validate(sources.get(0), patched);
        }
        File tmp = new File(folder, "preparation.tmp");
        List<File> files = new ArrayList<>();
        for (int i = 0; i < sources.size(); i++) {
            VideoDex.active();
            boolean base = i == 0;
            String part = (i + 1) + " / " + sources.size();
            progress.step(tr("Creating copy · ") + part);
            archive.part(sources.get(i), base, tmp, base && extras != null ? patched : null);
            if (base && extras != null && !patched.delete()) throw new IOException(tr("Could not clean up."));
            VideoDex.active();
            File out = new File(folder, base ? "base.apk" : "part" + i + ".apk");
            progress.step(tr("Signing locally · ") + part);
            new ApkSigner.Builder(Collections.singletonList(identity))
                    .setInputApk(tmp).setOutputApk(out)
                    .setMinSdkVersion(21)
                    .setV1SigningEnabled(true).setV2SigningEnabled(true)
                    .setV3SigningEnabled(true).setV4SigningEnabled(false)
                    .setOtherSignersSignaturesPreserved(false)
                    .setAlignmentPreserved(false).setLibraryPageAlignmentBytes(16384)
                    .build().sign();
            if (!tmp.delete()) throw new IOException(tr("Could not clean up."));
            verify(out, fingerprint);
            try (ZipFile apk = new ZipFile(out)) {
                if (!app.copy.equals(ManifestEditor.read(apk).getPackageName())) {
                    throw new IOException(tr("The copy has the wrong package name."));
                }
            }
            files.add(out);
        }
        int count = archive.finish();
        VideoDex.active();
        return new Result(files, archive.version(), count, fingerprint);
    }
}
