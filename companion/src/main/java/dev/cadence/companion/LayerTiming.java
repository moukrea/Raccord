package dev.cadence.companion;

import dev.cadence.core.Rates;
import dev.cadence.core.Timeline;
import java.util.Arrays;

/**
 * SurfaceFlinger --latency has a vsync period, then triples of desired, actual and ready times.
 * The ready time is a fence, not a frame timestamp. The actual time is quantised by the screen.
 * Never equate the vsync header or the UI frame rate with the movie rate.
 */
final class LayerTiming {
    private static final long SECOND = 1_000_000_000L;
    private static final long FRESH = 1_800_000_000L;
    private static final long[] EMPTY = new long[0];
    private final Timeline desired = new Timeline();
    private final Quantized requested = new Quantized();
    private final Quantized actual = new Quantized();
    private long newestWanted, newestActual, lastWantedPresentation;
    private long period, stableSince;
    private int accepted;

    private static final class Quantized {
        // A 23.976/24 (or 29.97/30) distinction can require many seconds of displayed frames.
        private static final int CAPACITY = 2400;
        private static final double[] RATES = {
            Rates.FILM, 24, 25, Rates.NTSC, 30, 2 * Rates.FILM, 48, 50, 2 * Rates.NTSC, 60
        };
        private final long[] times = new long[CAPACITY];
        private final double[] error = new double[CAPACITY];
        private int size;

        void add(long ns) {
            if (size > 0 && ns - times[size - 1] > 350_000_000) size = 0;
            if (size == times.length) {
                System.arraycopy(times, 600, times, 0, times.length - 600);
                size -= 600;
            }
            times[size++] = ns;
        }

        boolean vsyncAligned(long period) {
            if (size < 20 || period < 4_000_000 || period > 50_000_000) return false;
            int first = Math.max(0, size - 96);
            for (int i = first + 1; i < size; i++) {
                long remainder = (times[i] - times[first]) % period;
                if (Math.min(remainder, period - remainder) > 250_000) return false;
            }
            return true;
        }

        private boolean plausible(int begin, int length, double fps, long period, double observed) {
            double frame = SECOND / fps;
            if (Math.abs(observed - fps) < fps * .04) {
                for (int i = 0; i < length; i++) {
                    error[i] = times[begin + i] - times[begin] - i * frame;
                }
                Arrays.sort(error, 0, length);
                int trim = length / 50;
                if (error[length - trim - 1] - error[trim] <= period * 1.10 + 300_000) return true;
            }
            // With a few dropped frames a sequential frame counter drifts. Fold timestamps
            // modulo the hypothesised source period, then bound their shortest circular arc.
            // Do this only well below saturation, where one vsync is informative.
            if (frame < 1.45 * period || length < 60 || observed > fps * .995) return false;
            for (int i = 0; i < length; i++) {
                error[i] = (times[begin + i] - times[begin]) % frame;
            }
            Arrays.sort(error, 0, length);
            int keep = length - length / 20;
            double extent = frame;
            for (int i = 0; i < length; i++) {
                int j = i + keep - 1;
                double last = j >= length ? error[j - length] + frame : error[j];
                extent = Math.min(extent, last - error[i]);
            }
            return extent <= period * 1.08 + 300_000;
        }

        double estimate(long period) {
            if (size < 40 || period < 4_000_000 || period > 50_000_000) return 0;
            // Seek the longest coherent suffix. Shorten it on a skip or change of rate.
            for (int length = size; length >= 40; length = length * 2 / 3) {
                int begin = size - length;
                long span = times[size - 1] - times[begin];
                if (span < 1_750_000_000L) break;
                double approx = (length - 1.0) * SECOND / span;
                double possible = 0;
                for (double fps : RATES) {
                    if (approx < fps * .85 || approx > fps * 1.035) continue;
                    if (fps * period >= .985 * SECOND) continue;
                    if (!plausible(begin, length, fps, period, approx)) continue;
                    // At least one full vsync of drift separates NTSC from its integer twin.
                    // Otherwise the last vsync rounding error could decide the result.
                    if (fps != 25 && fps != 50 && span < 1_100L * period) return 0;
                    if (possible != 0) return 0;
                    possible = fps;
                }
                if (possible != 0) return possible;
            }
            return 0;
        }
    }

    private static long[] parse(String line) {
        String[] parts = line.trim().split("\\s+");
        if (parts.length != 1 && parts.length != 3) return EMPTY;
        try {
            long[] parsed = new long[parts.length];
            for (int i = 0; i < parts.length; i++) parsed[i] = Long.parseLong(parts[i]);
            return parsed;
        } catch (NumberFormatException ignored) {
            return EMPTY;
        }
    }

    void accept(String line, long nowNs) {
        long[] row = parse(line);
        if (row.length == 1) {
            if (row[0] != period) {
                period = row[0];
                actual.size = requested.size = 0;
                desired.reset();
                stableSince = 0;
            }
            return;
        }
        if (row.length != 3) return;
        long wanted = row[0], shown = row[1];
        // Ignore zero-initialized, pending (LONG_MAX), ancient and future slots.
        long past = nowNs - 7 * SECOND;
        boolean displayed = shown > 0 && shown >= past && shown < nowNs + 50_000_000L;
        if (wanted > newestWanted && (wanted >= past || displayed) && wanted < nowNs + 250_000_000L) {
            double previous = desired.rate();
            desired.add(wanted / 1000);
            if (previous != desired.rate()) stableSince = desired.rate() == 0 ? 0 : wanted;
            requested.add(wanted);
            newestWanted = wanted;
            lastWantedPresentation = displayed ? shown : wanted;
            accepted++;
        }
        // A pending slot may have been read before its presentation fence became available.
        if (displayed && wanted == newestWanted && wanted > 0) lastWantedPresentation = shown;
        if (shown > newestActual && displayed) {
            actual.add(shown);
            newestActual = shown;
            accepted++;
        }
    }

    int count() { return accepted; }

    boolean active(long nowNs) {
        return accepted > 0 && nowNs - Math.max(newestActual, newestWanted) < FRESH;
    }

    boolean precise(long nowNs) {
        return newestWanted > 0 && nowNs - lastWantedPresentation < FRESH && desired.rate() != 0
                && !requested.vsyncAligned(period);
    }

    long stableMs(long nowNs) {
        return precise(nowNs) && stableSince > 0 ? (newestWanted - stableSince) / 1_000_000L : 0;
    }

    double rate(long nowNs) {
        if (precise(nowNs)) return desired.rate();
        double scheduled = newestWanted > 0 && nowNs - lastWantedPresentation < FRESH
                ? requested.estimate(period) : 0;
        double visible = newestActual > 0 && nowNs - newestActual < FRESH ? actual.estimate(period) : 0;
        if (scheduled != 0 && visible != 0 && scheduled != visible) return 0;
        return scheduled != 0 ? scheduled : visible;
    }
}
