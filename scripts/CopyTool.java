package dev.cadence.copy;

import java.io.File;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.util.Iterator;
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
    private static TileComposer.Image decode(byte[] data) throws IOException {
        try (ImageInputStream stream = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new IOException("No image reader");
            ImageReader reader = readers.next();
            try {
                reader.setInput(stream);
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (!TileComposer.Image.supported(w, h)) throw new IOException("Unexpected banner size");
                BufferedImage b = reader.read(0);
                return new TileComposer.Image(w, h, b.getRGB(0, 0, w, h, null, 0, w));
            } finally {
                reader.dispose();
            }
        }
    }

    private static CopyBuilder.Banner banners(Path folder, PlayerApp app) throws IOException {
        TileComposer.Image mask = decode(Files.readAllBytes(Path.of("assets/tile-mask.png")));
        return original -> {
            byte[] data;
            try {
                TileComposer.Image out = TileComposer.compose(decode(original), mask);
                BufferedImage tile = new BufferedImage(out.width, out.height, BufferedImage.TYPE_INT_ARGB);
                tile.setRGB(0, 0, out.width, out.height, out.pixels, 0, out.width);
                ByteArrayOutputStream encoded = new ByteArrayOutputStream();
                ImageIO.write(tile, "png", encoded);
                data = encoded.toByteArray();
            } catch (IOException | IllegalArgumentException unsupported) {
                data = Files.readAllBytes(folder.resolve(app.name() + ".png"));
            }
            Files.write(folder.resolve(app.name() + "-rendered.png"), data);
            return data;
        };
    }

    public static void main(String[] args) throws Exception {
        PlayerApp app = PlayerApp.original(args[1]);
        CopyBuilder.Banner tile = banners(Path.of(args[2]), app);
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
        System.out.printf("%s → %s (%d) · %d APK · %d video calls%n", app.original, app.copy, result.version,
                result.files.size(), result.hooks);
    }
}
