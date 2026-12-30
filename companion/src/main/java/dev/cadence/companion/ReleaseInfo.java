package dev.cadence.companion;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.util.regex.Pattern;

/** Only an official stable Raccord release can reach the Android package installer. */
final class ReleaseInfo {
    static final String API = "https://api.github.com/repos/moukrea/Raccord/releases/latest";
    static final String DOWNLOAD = "https://github.com/moukrea/Raccord/releases/download/v";
    static final int MAX_METADATA = 256 * 1024;
    static final int MAX_APK = 32 * 1024 * 1024;
    private static final String NUMBER = "(?:0|[1-9][0-9]{0,8})";
    private static final Pattern VERSION = Pattern.compile(NUMBER + "\\." + NUMBER + "\\." + NUMBER);
    final String version, url, hash, notes;
    final int size;

    ReleaseInfo(String tag, String link, String digest, long bytes, String body) throws IOException {
        if (!tag.startsWith("v") || !valid(tag.substring(1))) throw new IOException("Invalid stable version");
        version = tag.substring(1);
        url = DOWNLOAD + version + "/raccord.apk";
        if (!url.equals(link) || bytes < 1 || bytes > MAX_APK || !digest.matches("sha256:[0-9a-f]{64}")) {
            throw new IOException("Unexpected release asset");
        }
        size = (int) bytes;
        hash = digest.substring(7);
        StringBuilder text = new StringBuilder();
        for (String line : body.split("\\r?\\n")) {
            if (!line.startsWith("- ") && !line.startsWith("## ")) continue;
            if (text.length() > 0) text.append('\n');
            text.append(line.startsWith("- ") ? "• " + line.substring(2) : line.substring(3));
            if (text.length() >= 4000) break;
        }
        notes = text.substring(0, Math.min(4000, text.length()));
    }

    static boolean valid(String version) {
        return version != null && VERSION.matcher(version).matches();
    }

    static boolean newer(String candidate, String installed) {
        if (!valid(candidate) || !valid(installed)) return false;
        String[] a = candidate.split("\\."), b = installed.split("\\.");
        for (int i = 0; i < a.length; i++) {
            int diff = Integer.compare(Integer.parseInt(a[i]), Integer.parseInt(b[i]));
            if (diff != 0) return diff > 0;
        }
        return false;
    }

    static boolean allowed(URI uri) {
        if (!"https".equals(uri.getScheme()) || uri.getRawUserInfo() != null ||
                uri.getPort() != -1 || uri.getRawFragment() != null) return false;
        if ("release-assets.githubusercontent.com".equals(uri.getHost())) return true;
        if (API.equals(uri.toString())) return true;
        String s = uri.toString();
        String suffix = "/raccord.apk";
        return s.startsWith(DOWNLOAD) && s.endsWith(suffix) && s.length() > DOWNLOAD.length() + suffix.length()
                && valid(s.substring(DOWNLOAD.length(), s.length() - suffix.length()));
    }

    static long copy(InputStream in, OutputStream out, long limit) throws IOException {
        byte[] buffer = new byte[65536];
        long count = 0;
        for (int n; (n = in.read(buffer)) != -1;) {
            count += n;
            if (count > limit || Thread.currentThread().isInterrupted()) throw new IOException("Download interrupted");
            out.write(buffer, 0, n);
        }
        return count;
    }
}
