import com.android.apksig.ApkVerifier;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.zip.ZipFile;

/** Verify publisher certificates on the original APK and on every APK of a split distribution. */
public final class CheckSigners {
    private static final Map<String, String> CERTS = Map.of(
        "2f19adeb284eb36f7f07786152b9a1d14b21653203ad0b04ebbf9c73ab6d7625", "com.amazon.amazonvideo.livingroom",
        "b4d251e979ea974d8f070feb5ab69fc4c2873f4e8add421ff63ad5f2789d63d4", "com.disney.disneyplus"
    );

    static String verify(File file) throws Exception {
        var result = new ApkVerifier.Builder(file).build().verify();
        if (!result.isVerified() || result.getSignerCertificates().size() != 1)
            throw new IllegalArgumentException("Invalid Android signature or signer count");
        byte[] cert = result.getSignerCertificates().get(0).getEncoded();
        String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(cert));
        String pkg = CERTS.get(digest);
        if (pkg == null) throw new IllegalArgumentException("Unrecognized publisher certificate " + digest);
        return pkg;
    }

    public static void main(String[] args) throws Exception {
        File original = new File(args[0]);
        try (ZipFile zip = new ZipFile(original)) {
            if (zip.getEntry("AndroidManifest.xml") != null) {
                System.out.println(verify(original) + " 1");
                return;
            }
            Path part = Files.createTempFile(Path.of(args[1]), "part-", ".apk");
            int count = 0;
            String signer = null;
            try {
                for (var entry : zip.stream().filter(e -> e.getName().endsWith(".apk")).toList()) {
                    try (var in = zip.getInputStream(entry)) {
                        Files.copy(in, part, StandardCopyOption.REPLACE_EXISTING);
                    }
                    String pkg = verify(part.toFile());
                    if (signer != null && !signer.equals(pkg))
                        throw new IllegalArgumentException("Different publishers in the same archive");
                    signer = pkg;
                    count++;
                }
                if (count == 0) throw new IllegalArgumentException("Missing APKs");
                System.out.println(signer + " " + count);
            } finally {
                Files.deleteIfExists(part);
            }
        }
    }
}
