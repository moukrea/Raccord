import app.morphe.patcher.patch.PatchBundleSignature;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

/** Use Morphe's own signature verifier and pin this project's public key. */
public final class CheckBundle {
    public static void main(String[] args) throws Exception {
        var verifier = PatchBundleSignature.INSTANCE;
        String publicKey = Files.readString(Path.of(args[1])).trim();
        if (!publicKey.equals(verifier.verify(new File(args[0])))) {
            throw new SecurityException("Bundle non signé ou signé par une autre clé");
        }
        String fingerprint = verifier.fingerprint(publicKey);
        System.out.println(args.length == 3 && args[2].equals("--fingerprint") ? fingerprint :
                "Signature du bundle vérifiée · " + fingerprint);
    }
}
