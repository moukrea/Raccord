package dev.cadence.copy;

import static dev.cadence.copy.Words.tr;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Only verified installations of these two TV players can be used as input. */
public enum PlayerApp {
    PRIME("Prime Video", "com.amazon.amazonvideo.livingroom", "dev.cadence.alt.prime",
            "2f19adeb284eb36f7f07786152b9a1d14b21653203ad0b04ebbf9c73ab6d7625"),
    DISNEY("Disney+", "com.disney.disneyplus", "dev.cadence.alt.disney",
            "b4d251e979ea974d8f070feb5ab69fc4c2873f4e8add421ff63ad5f2789d63d4");

    public final String title;
    public final String original;
    public final String copy;
    public final String publisher;

    PlayerApp(String title, String original, String copy, String publisher) {
        this.title = title;
        this.original = original;
        this.copy = copy;
        this.publisher = publisher;
    }

    public static PlayerApp original(String id) {
        for (PlayerApp p : values()) if (p.original.equals(id)) return p;
        throw new IllegalArgumentException(tr("Unsupported TV app."));
    }

    public static String fingerprint(byte[] certificate) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(certificate);
            StringBuilder id = new StringBuilder(64);
            for (byte b : digest) {
                id.append(Character.forDigit((b & 0xff) >>> 4, 16));
                id.append(Character.forDigit(b & 15, 16));
            }
            return id.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Namespace only identities declared by this package. Android and third-party permissions stay intact. */
    String isolate(String id) {
        if (id.equals(original)) return copy;
        if (id.startsWith(original + ".")) return copy + id.substring(original.length());
        return copy + ".local." + id;
    }
}
