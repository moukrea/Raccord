package dev.cadence.companion;

import android.content.SharedPreferences;
import android.media.AudioManager;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Blocking work confined to a worker thread. Never dump raw text to files or logs. */
final class SurfaceReader {
    private final Map<String, LayerTiming> layers = new HashMap<>();

    private final PrimeLayout prime = new PrimeLayout();

    static final class Result {
        final int app;
        final double fps;
        final boolean precise;
        final boolean moving, preview;
        final int count;
        final long stableMs;
        Result(int app, double fps, boolean precise, boolean moving, int count, long stableMs) {
            this(app, fps, precise, moving, count, stableMs, false);
        }
        Result(int app, double fps, boolean precise, boolean moving, int count, long stableMs, boolean preview) {
            this.preview = preview;
            this.stableMs = stableMs;
            this.app = app;
            this.fps = fps;
            this.precise = precise;
            this.moving = moving;
            this.count = count;
        }
    }

    static final class DiagnosticException extends IOException {
        DiagnosticException(String service, String reason) { super(service + " " + reason); }
    }

    private static void run(Consumer<String> sink, String... args) throws IOException, InterruptedException {
        ArrayList<String> cmd = new ArrayList<>(Arrays.asList("/system/bin/dumpsys", "-t", "2"));
        cmd.addAll(Arrays.asList(args));
        Process process = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                process.getInputStream(), StandardCharsets.UTF_8))) {
            int lines = 0;
            String line;
            while ((line = r.readLine()) != null) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
                if (++lines > 12000 || line.contains("Permission Denial") || line.contains("Permission denied")
                        || line.contains("Can't find service") || line.contains("SERVICE TIMEOUT")) {
                    throw new DiagnosticException(args[0], lines > 12000 ? "limit" :
                            line.contains("TIMEOUT") ? "timeout" : line.contains("find service") ? "missing" : "denied");
                }
                sink.accept(line);
            }
            if (!process.waitFor(500, TimeUnit.MILLISECONDS) || process.exitValue() != 0 || lines == 0) {
                throw new DiagnosticException(args[0], lines == 0 ? "empty" : "process failed");
            }
        } finally {
            process.destroy();
        }
    }

    Result read(SharedPreferences prefs, AudioManager audio) throws IOException, InterruptedException {
        Set<String> names = new LinkedHashSet<>();
        Targets.Scene scene = new Targets.Scene();
        run(line -> {
            int app = scene.accept(line);
            if (app >= 0 && prefs.getBoolean(Targets.IDS[app], true)) names.add(line);
        }, "SurfaceFlinger", "--list");
        int focus = scene.target();
        names.removeIf(name -> Targets.layer(name) != focus);
        // Ask only about media activity (never the microphone) and only for this known ambiguity.
        boolean ignitionPair = prime.select(names,
                Targets.menuOnly(names, false) && audio != null && audio.isMusicActive());
        layers.keySet().retainAll(names);
        if (names.isEmpty() || names.size() > 5) return new Result(-1, 0, false, false, 0, 0);
        Result chosen = null;
        int count = 0;
        for (String name : names) {
            LayerTiming layer = layers.computeIfAbsent(name, n -> new LayerTiming());
            // The layer name is passed verbatim as one argv entry. There is no shell.
            run(line -> layer.accept(line, System.nanoTime()), "SurfaceFlinger", "--latency", name);
            count += layer.count();
            long now = System.nanoTime();
            if (!layer.active(now)) continue;
            double rate = layer.rate(now);
            if (chosen != null && chosen.fps > 0 && rate > 0 && rate != chosen.fps) {
                return new Result(focus, 0, false, false, count, 0);
            }
            if (chosen == null || chosen.fps == 0 || layer.precise(now)) {
                chosen = new Result(focus, rate, layer.precise(now), true, count, layer.stableMs(now));
            }
        }
        if (ignitionPair && chosen != null && chosen.fps > 0) {
            if (prime.begin(System.nanoTime())) {
                try {
                    // Optional geometry on older Ignite layouts. Discard unrelated lines immediately.
                    run(prime::accept, "SurfaceFlinger");
                    prime.finish(System.nanoTime(), true);
                } catch (IOException | RuntimeException ignored) {
                    prime.finish(System.nanoTime(), false);
                }
            }
            if (prime.preview()) return new Result(focus, chosen.fps, chosen.precise, true, count, 0, true);
        }
        return chosen == null ? new Result(focus, 0, false, false, count, 0) : chosen;
    }
}
