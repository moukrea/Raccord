package dev.cadence.copy;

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
    private CopyBuilder() {}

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
            throw new IOException("Signature absente, invalide ou non reconnue. Conserve la version officielle.");
        }
    }

    /** A settings change can kill the entire process on Android TV. Recover the private cache only. */
    public static Result recover(File folder, int parts, long version, int hooks, String signer) throws IOException {
        if (parts < 1 || parts > 128 || version < 0 || hooks < 1 || signer == null || signer.length() != 64) {
            throw new IOException("Préparation incomplète.");
        }
        List<File> files = new ArrayList<>();
        for (int i = 0; i < parts; i++) {
            File part = new File(folder, i == 0 ? "base.apk" : "part" + i + ".apk");
            if (!part.isFile() || !part.canRead() || part.length() < 1) throw new IOException("Préparation expirée.");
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
                    throw new IOException("Le paquet ou la version de la copie a changé.");
                }
            }
        }
    }

    public static Result build(PlayerApp app, List<File> sources, File folder,
                               byte[] tile, byte[] extension, PrivateKey key,
                               X509Certificate cert, Progress progress) throws Exception {
        if (sources.isEmpty() || sources.size() > 128) throw new IOException("Nombre de parties non pris en charge.");
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Dossier inaccessible.");
        String[] old = folder.list();
        if (old == null || old.length != 0) throw new IOException("Dossier de préparation occupé.");
        long total = 0;
        for (File source : sources) {
            if (!source.isFile() || !source.canRead()) {
                throw new IOException("Impossible de lire l’application installée. Essaie le mode ADB.");
            }
            total += source.length();
        }
        if (folder.getUsableSpace() < 3 * total + (64L << 20)) {
            throw new IOException("Espace libre insuffisant. Prévois " + (3 * total / 1048576 + 65) + " Mio.");
        }
        String fingerprint = PlayerApp.fingerprint(cert.getEncoded());
        if (fingerprint.equals(app.publisher)) throw new IOException("Identité de copie incorrecte.");
        int n = 0;
        for (File file : sources) {
            VideoDex.active();
            progress.step("Vérification de l’original · " + (++n) + " / " + sources.size());
            verify(file, app.publisher);
        }
        ApkSigner.SignerConfig identity = new ApkSigner.SignerConfig.Builder("CADENCE", key,
                Collections.singletonList(cert)).build();
        Objects.requireNonNull(extension);
        Objects.requireNonNull(tile);
        CopyArchive archive = new CopyArchive(app, tile, extension, progress);
        File tmp = new File(folder, "preparation.tmp");
        List<File> files = new ArrayList<>();
        for (int i = 0; i < sources.size(); i++) {
            VideoDex.active();
            boolean base = i == 0;
            String part = (i + 1) + " / " + sources.size();
            progress.step("Création de la copie · " + part);
            archive.part(sources.get(i), base, tmp);
            VideoDex.active();
            File out = new File(folder, base ? "base.apk" : "part" + i + ".apk");
            progress.step("Signature locale · " + part);
            new ApkSigner.Builder(Collections.singletonList(identity))
                    .setInputApk(tmp).setOutputApk(out)
                    .setMinSdkVersion(21)
                    .setV1SigningEnabled(true).setV2SigningEnabled(true)
                    .setV3SigningEnabled(true).setV4SigningEnabled(false)
                    .setOtherSignersSignaturesPreserved(false)
                    .setAlignmentPreserved(false).setLibraryPageAlignmentBytes(16384)
                    .build().sign();
            if (!tmp.delete()) throw new IOException("Nettoyage impossible.");
            verify(out, fingerprint);
            try (ZipFile apk = new ZipFile(out)) {
                if (!app.copy.equals(ManifestEditor.read(apk).getPackageName())) {
                    throw new IOException("La copie porte un identifiant incorrect.");
                }
            }
            files.add(out);
        }
        int count = archive.finish();
        VideoDex.active();
        return new Result(files, archive.version(), count, fingerprint);
    }
}
