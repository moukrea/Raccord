package dev.cadence.companion;

import android.content.Context;
import dev.cadence.copy.PlayerApp;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** GitHub-shaped responses available only inside the isolated copy test build. */
final class ReleaseTransport {
    static void fetch(Context context, String address, int limit, OutputStream dest) throws IOException {
        throw new IOException("Network disabled in copy tests");
    }

    static void patches(Context context, String address, int limit, OutputStream dest) throws IOException {
        if (address.endsWith("/raccord-morphe.apk")) {
            try (InputStream input = context.getAssets().open("fixture/module.bin")) {
                ReleaseInfo.copy(input, dest, limit);
            }
            return;
        }
        String project = "lab/raccord";
        String url = PatchSource.download(project, "v1", "fixture.mpp");
        try (InputStream input = context.getAssets().open("fixture/bundle.bin")) {
            ByteArrayOutputStream raw = new ByteArrayOutputStream();
            ReleaseInfo.copy(input, raw, PatchSource.MAX_BYTES);
            byte[] binary = raw.toByteArray();
            if (address.equals(PatchSource.api(project))) {
                String json = "{\"draft\":false,\"prerelease\":false,\"tag_name\":\"v1\",\"assets\":[" +
                        "{\"name\":\"fixture.mpp\",\"state\":\"uploaded\",\"size\":" + binary.length +
                        ",\"browser_download_url\":\"" + url + "\",\"digest\":\"sha256:" + PlayerApp.fingerprint(binary) + "\"}]}";
                dest.write(json.getBytes(StandardCharsets.UTF_8));
            } else if (address.equals(url)) {
                dest.write(binary);
            } else if (address.endsWith("/" + PatchSource.FEATURED_FILE)) {
                dest.write(0);
            } else throw new IOException("Unexpected asset");
        }
    }
}
