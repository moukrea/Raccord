package dev.cadence.companion;

import android.content.Context;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Compiled instead of the GitHub transport in the disposable updater exercise. */
final class ReleaseTransport {
    private ReleaseTransport() {}

    static void fetch(Context context, String address, int limit, OutputStream dest) throws IOException {
        String file = ReleaseInfo.API.equals(address) ? "fixture/release.json" : "fixture/candidate.bin";
        try (InputStream input = context.getAssets().open(file)) {
            ReleaseInfo.copy(input, dest, limit);
        }
    }
}
