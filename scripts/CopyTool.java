package dev.cadence.copy;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Desktop driver and integration test. The on-TV application does not include this class. */
public final class CopyTool {
    public static void main(String[] args) throws Exception {
        PlayerApp app = PlayerApp.original(args[1]);
        byte[] tile = Files.readAllBytes(Path.of(args[2], app.name() + ".png"));
        if (args[0].equals("morphe") && args.length == 5) {
            // patch-separate.sh verifies the local signature before passing a merged Morphe APK.
            CopyArchive archive = new CopyArchive(app, tile, null, System.out::println);
            archive.part(new File(args[3]), true, new File(args[4]));
            archive.finish();
            System.out.printf("%s → %s (%d)%n", app.original, app.copy, archive.version());
            return;
        }
        if (!args[0].equals("installed") || args.length < 7) throw new IllegalArgumentException("Invalid usage");
        byte[] payload = Files.readAllBytes(Path.of(args[3]));
        File folder = new File(args[4]);
        String alias = args[5];
        KeyStore store = KeyStore.getInstance("PKCS12");
        char[] password = Files.readString(Path.of(alias + ".password")).trim().toCharArray();
        PrivateKey key;
        try (InputStream stream = Files.newInputStream(Path.of(alias + ".p12"))) {
            store.load(stream, password);
            key = (PrivateKey) store.getKey("cadence", password);
        } finally {
            Arrays.fill(password, '\0');
        }
        X509Certificate cert = (X509Certificate) store.getCertificate("cadence");
        List<File> files = new ArrayList<>();
        for (int i = 6; i < args.length; i++) files.add(new File(args[i]));
        CopyBuilder.Result result = CopyBuilder.build(app, files, folder, tile, payload, key, cert, System.out::println);
        System.out.printf("%s → %s (%d) · %d APK · %d appels%n", app.original, app.copy, result.version,
                result.files.size(), result.hooks);
    }
}
