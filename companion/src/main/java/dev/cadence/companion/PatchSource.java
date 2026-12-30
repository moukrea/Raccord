package dev.cadence.companion;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import dev.cadence.copy.PlayerApp;

/** A user-selected GitHub project, never a free-form download or an updater URL. */
final class PatchSource {
    static final String FEATURED = "semicoloncolonel/tv-stream-patches";
    static final String FEATURED_SIGNER = "6sNE7CnUmEbvfVcaYklfOzJuN60m4+HH2LKlqlxhSN0=";
    static final String FEATURED_TAG = "v1.3.2";
    static final String FEATURED_FILE = "patches-1.3.2.mpp";
    static final String FEATURED_DIGEST = "67ce9def781d5e03940d09e019d78b8d46dec12f6375579ab947a972d2985c8d";
    static final int MAX_BYTES = 24 * 1024 * 1024;
    private static final String GH = "https://github.com/";
    private static final Pattern REPO = Pattern.compile("[A-Za-z0-9][A-Za-z0-9-]{0,38}/[A-Za-z0-9_][A-Za-z0-9_.-]{0,99}");
    private static final Pattern COMPONENT = Pattern.compile("[a-zA-Z0-9_][a-zA-Z0-9_.+-]{0,159}");
    private static final Pattern DISPLAY = Pattern.compile("[\\p{Cc}\\p{Cf}]");

    private PatchSource() {}

    static String repo(String text) {
        String value = text.trim();
        if (value.startsWith(GH)) value = value.substring(GH.length());
        if (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        if (!REPO.matcher(value).matches() || value.contains("..")) throw new IllegalArgumentException("Invalid GitHub project");
        return value;
    }

    static String api(String project) {
        return "https://api.github.com/repos/" + repo(project) + "/releases/latest";
    }

    static String download(String project, String tag, String filename) {
        if (!COMPONENT.matcher(tag).matches() || !COMPONENT.matcher(filename).matches()
                || !filename.endsWith(".mpp") || tag.contains("..") || filename.contains("..")) {
            throw new IllegalArgumentException("Invalid patch file");
        }
        return GH + repo(project) + "/releases/download/" + tag + "/" + filename;
    }

    static boolean accepts(String start, URI uri) {
        if (!validStart(start)) return false;
        if (!"https".equals(uri.getScheme()) || uri.getRawUserInfo() != null || uri.getPort() != -1 ||
                uri.getRawFragment() != null || uri.getHost() == null) return false;
        if ("release-assets.githubusercontent.com".equals(uri.getHost())) return start.startsWith(GH);
        return start.equals(uri.toString()) &&
                (start.startsWith("https://api.github.com/repos/") || start.startsWith(GH));
    }

    private static boolean validStart(String value) {
        String module = "/raccord-morphe.apk";
        if (value.startsWith(ReleaseInfo.DOWNLOAD) && value.endsWith(module) &&
                value.length() > ReleaseInfo.DOWNLOAD.length() + module.length()) {
            return ReleaseInfo.valid(value.substring(ReleaseInfo.DOWNLOAD.length(), value.length() - module.length()));
        }
        String api = "https://api.github.com/repos/";
        String end = "/releases/latest";
        try {
            if (value.startsWith(api) && value.endsWith(end) && value.length() > api.length() + end.length()) {
                return api(value.substring(api.length(), value.length() - end.length())).equals(value);
            }
            if (!value.startsWith(GH)) return false;
            String[] path = value.substring(GH.length()).split("/", -1);
            return path.length == 6 && download(path[0] + "/" + path[1], path[4], path[5]).equals(value);
        } catch (IllegalArgumentException invalid) { return false; }
    }

    static boolean isFeatured(String digest) {
        return FEATURED_DIGEST.equals(digest);
    }

    static boolean suggested(String digest, PlayerApp player, String name) {
        // Only these bytecode patches were reviewed for this exact release.
        if (!isFeatured(digest)) return true;
        return player == PlayerApp.PRIME ? name.equals("Force highest quality") :
                name.equals("Skip launch video") || name.equals("Hide rating prompt");
    }

    static String clean(String value, int max) {
        String text = DISPLAY.matcher(value).replaceAll(" ").trim();
        return text.substring(0, Math.min(text.length(), max));
    }

    static void validateName(String name) throws IOException {
        if (name.isEmpty() || !clean(name, 120).equals(name)) throw new IOException("Invalid patch name");
    }

    static String selection(List<String> values) {
        if (values.isEmpty()) return "";
        List<String> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        return PlayerApp.fingerprint(String.join("\n", sorted).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
