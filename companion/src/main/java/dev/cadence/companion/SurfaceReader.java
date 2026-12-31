package dev.cadence.companion;

import android.content.SharedPreferences;
import android.media.AudioManager;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Blocking work confined to a worker thread. Never dump raw text to files or logs. */
final class SurfaceReader {
    private final Map<String, LayerTiming> layers = new HashMap<>();

    private final PrimeLayout prime = new PrimeLayout();

    static final class Result {
        final int app;
        final double fps;
        final boolean precise;
        final boolean moving, preview, measurementOnly;
        final int count;
        final long stableMs;
        Result(int app, double fps, boolean precise, boolean moving, int count, long stableMs) {
            this(app, fps, precise, moving, count, stableMs, false);
        }
        Result(int app, double fps, boolean precise, boolean moving, int count, long stableMs, boolean preview) {
            this(app, fps, precise, moving, count, stableMs, preview, false);
        }
        Result(int app, double fps, boolean precise, boolean moving, int count, long stableMs, boolean preview,
                boolean measurementOnly) {
            this.measurementOnly = measurementOnly;
            this.preview = preview;
            this.stableMs = stableMs;
            this.app = app;
            this.fps = fps;
            this.precise = precise;
            this.moving = moving;
            this.count = count;
        }
    }

    Result read(SharedPreferences prefs, AudioManager audio) throws IOException, InterruptedException {
        Set<String> names = new LinkedHashSet<>();
        Targets.Scene scene = new Targets.Scene();
        SurfaceDump.run(line -> {
            int app = scene.accept(line);
            if (app >= 0 && prefs.getBoolean(Targets.IDS[app], true)) names.add(line);
        }, "--list");
        int focus = scene.target();
        names.removeIf(name -> Targets.layer(name) != focus);
        Targets.removeContainers(names);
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
            // Only feed complete samples into the history. A truncated dump must not bias the next poll.
            ArrayList<String> sample = new ArrayList<>(128);
            SurfaceDump.run(sample::add, "--latency", name);
            long now = System.nanoTime();
            for (String line : sample) layer.accept(line, now);
            count += layer.count();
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
                    SurfaceDump.run(prime::accept);
                    prime.finish(System.nanoTime(), true);
                } catch (IOException | RuntimeException ignored) {
                    prime.finish(System.nanoTime(), false);
                }
            }
            if (prime.preview()) return new Result(focus, chosen.fps, chosen.precise, true, count, 0, true);
        }
        if (chosen == null) return new Result(focus, 0, false, false, count, 0);
        if (Targets.measurementOnly(names)) {
            return new Result(focus, chosen.fps, chosen.precise, true, count, chosen.stableMs, false, true);
        }
        return chosen;
    }
}
