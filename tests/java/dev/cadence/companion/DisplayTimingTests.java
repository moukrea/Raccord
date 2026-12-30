package dev.cadence.companion;

import dev.cadence.core.Rates;
import dev.cadence.core.SwitchGate;

import java.util.Random;

/** Reproduce playback on six TV modes. A wrong switch is worse than declining an ambiguous case. */
public final class DisplayTimingTests {
    private static final double[] SOURCES = {Rates.FILM, 24, 25, Rates.NTSC, 30, 2 * Rates.FILM,
            48, 50, 2 * Rates.NTSC, 60};
    private static final double[] DISPLAYS = {50, 2 * Rates.NTSC, 60, 100, 4 * Rates.NTSC, 120};
    private enum Trace { DISPLAYED, WITH_DROPS, WITH_PTS }

    private static boolean run(double source, double hz, int seed, Trace trace) {
        LayerTiming timing = new LayerTiming();
        SwitchGate gate = new SwitchGate(2200, 9000, 4500);
        Random random = new Random(14 + seed);
        long period = Math.round(1e9 / hz);
        long start = 4_000_000_000_000L;
        timing.accept(Long.toString(period), start);
        double phase = random.nextDouble();
        long lastCheck = 0;
        double selected = 0;
        for (int i = 0; i < Math.floor(source * 44); i++) {
            if (trace == Trace.WITH_DROPS && random.nextDouble() < .015) continue;
            long wanted = trace == Trace.WITH_PTS ? start + Math.round(i * 1e9 / source) : 0;
            // Quantise to a display refresh, vary start phase and add ±40 µs measurement jitter.
            long shown = start + Math.round(i * 1e9 / source / period + phase) * period
                    + random.nextInt(80001) - 40000;
            timing.accept(wanted + " " + shown + " " + (shown - 299100), shown);
            if (shown - lastCheck <= 950_000_000L) continue;
            lastCheck = shown;
            selected = gate.update(shown / 1_000_000, timing.rate(shown), timing.stableMs(shown));
            if (selected != 0 && selected != source) {
                throw new AssertionError(trace + " " + source + " at " + hz + " with seed "
                        + seed + " switched to " + selected + " on frame " + i);
            }
        }
        return selected != 0;
    }

    public static void main(String[] args) {
        for (Trace trace : Trace.values()) {
            int measured = 0, total = 0;
            for (double fps : SOURCES) {
                for (double hz : DISPLAYS) {
                    // This exercise only covers rates below display saturation.
                    if (fps * 1.04 >= hz) continue;
                    for (int seed = 1; seed <= 5; seed++) {
                        total++;
                        if (run(fps, hz, seed, trace)) measured++;
                    }
                }
            }
            int minimum = trace == Trace.WITH_PTS ? total : trace == Trace.WITH_DROPS ? 175 : 240;
            if (measured < minimum) throw new AssertionError("Too many unresolved cases for " + trace);
            System.out.println("OK — " + trace + " correct=" + measured + " unresolved="
                    + (total - measured) + " incorrect=0");
        }
    }
}
