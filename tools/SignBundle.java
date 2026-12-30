import app.morphe.patcher.patch.PatchBundleSignature;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;

/** Sign the same unsigned MPP on a disposable test identity or the pinned release identity. */
public final class SignBundle {
    public static void main(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException("Expected mode, bundle, public key file");
        var api = PatchBundleSignature.INSTANCE;
        File bundle = new File(args[1]);
        Path key = Path.of(args[2]);
        String secret;
        switch (args[0]) {
            case "trial" -> {
                if (Files.exists(key)) throw new IllegalStateException("Test key file exists");
                byte[] seed = new byte[32];
                new SecureRandom().nextBytes(seed);
                secret = Base64.getEncoder().encodeToString(seed);
            }
            case "release" -> secret = System.getenv("MORPHE_SIGNING_KEY");
            default -> throw new IllegalArgumentException("Unknown signing mode");
        }
        if (secret == null || secret.isBlank()) throw new IllegalStateException("Missing signing key");
        String pub = api.sign(bundle, secret);
        if (args[0].equals("trial")) Files.writeString(key, pub + "\n");
        if (!pub.equals(Files.readString(key).trim()) || !pub.equals(api.verify(bundle))) {
            throw new SecurityException("Unexpected Morphe signer");
        }
        System.out.println("Morphe · " + api.fingerprint(pub));
    }
}
