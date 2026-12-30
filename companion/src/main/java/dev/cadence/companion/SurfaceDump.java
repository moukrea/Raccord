package dev.cadence.companion;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Read SurfaceFlinger only. Never include a layer name or any dump content in an error. */
final class SurfaceDump {
    private SurfaceDump() {}

    static final class Failure extends IOException {
        private static final long serialVersionUID = 1L;
        Failure(String reason) { super("SurfaceFlinger " + reason); }
    }

    static void run(Consumer<String> sink, String... options) throws IOException, InterruptedException {
        ArrayList<String> cmd = new ArrayList<>(Arrays.asList("/system/bin/dumpsys", "-t", "2", "SurfaceFlinger"));
        cmd.addAll(Arrays.asList(options));
        read(new ProcessBuilder(cmd).redirectErrorStream(true).start(), sink);
    }

    static void read(Process process, Consumer<String> sink) throws IOException, InterruptedException {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                process.getInputStream(), StandardCharsets.UTF_8))) {
            int lines = 0;
            String line;
            while ((line = r.readLine()) != null) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
                if (++lines > 12000) throw new Failure("limit");
                if (line.contains("Permission Denial") || line.contains("Permission denied")) {
                    throw new Failure("denied");
                }
                if (line.contains("Can't find service")) throw new Failure("missing");
                // dumpsys can exit successfully after printing a timeout and a partial result.
                if (line.contains("SERVICE TIMEOUT") ||
                        (line.startsWith("*** SERVICE ") && line.contains(" DUMP TIMEOUT"))) {
                    throw new Failure("timeout");
                }
                sink.accept(line);
            }
            // After EOF the process reaper can lag behind on a busy TV. Keep the wait bounded.
            if (!process.waitFor(1500, TimeUnit.MILLISECONDS)) throw new Failure("exit timeout");
            if (process.exitValue() != 0) throw new Failure("process failed");
            if (lines == 0) throw new Failure("empty");
        } finally {
            process.destroy();
        }
    }
}
