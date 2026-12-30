package dev.cadence.companion;

import android.content.Context;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import javax.net.ssl.HttpsURLConnection;

/** Keep explicitly requested patch downloads separate from the self-update policy. */
final class ReleaseTransport {
    private ReleaseTransport() {}

    static void fetch(Context context, String address, int limit, OutputStream dest) throws IOException {
        download(address, limit, dest, false);
    }

    static void patches(Context context, String address, int limit, OutputStream dest) throws IOException {
        download(address, limit, dest, true);
    }

    private static void download(String address, int limit, OutputStream dest, boolean patches) throws IOException {
        URI target = URI.create(address);
        for (int hops = 0; hops < 4; hops++) {
            if (!(patches ? PatchSource.accepts(address, target) : ReleaseInfo.allowed(target))) {
                throw new IOException("Unrecognised download location");
            }
            HttpsURLConnection http = (HttpsURLConnection) target.toURL().openConnection();
            try {
                http.setInstanceFollowRedirects(false);
                http.setConnectTimeout(12000);
                http.setReadTimeout(20000);
                http.setUseCaches(false);
                http.setRequestProperty("User-Agent", "Raccord-Android-TV");
                http.setRequestProperty("Accept-Encoding", "identity");
                if ("api.github.com".equals(target.getHost())) http.setRequestProperty("Accept", "application/vnd.github+json");
                int code = http.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String redirect = http.getHeaderField("Location");
                    if (redirect == null) throw new IOException("Missing update location");
                    target = target.resolve(redirect);
                    continue;
                }
                if (code != 200 || http.getContentLengthLong() > limit) throw new IOException("Update unavailable");
                try (InputStream input = http.getInputStream()) {
                    ReleaseInfo.copy(input, dest, limit);
                }
                return;
            } finally {
                http.disconnect();
            }
        }
        throw new IOException("Too many redirects");
    }
}
