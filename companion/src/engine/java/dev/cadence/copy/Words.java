package dev.cadence.copy;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** The desktop copy builder and the TV share the same messages. English works without Android. */
public final class Words {
    private static volatile Map<String, String> translations = Collections.emptyMap();

    private Words() {}

    public static void use(Map<String, String> messages) {
        translations = Collections.unmodifiableMap(new HashMap<>(messages));
    }

    public static boolean french() {
        return !translations.isEmpty();
    }

    public static String tr(String message) {
        return translations.getOrDefault(message, message);
    }
}
