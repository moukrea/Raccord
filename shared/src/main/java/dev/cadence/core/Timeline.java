package dev.cadence.core;

/**
 * Fixed-rate detector for presentation timestamps, in microseconds. Uses a regression over
 * a continuous run so a timescale rounded to milliseconds does not turn 23.976 into 24.
 * Seeks, frame repeats and mixed cadences invalidate the current run.
 */
public final class Timeline {
    private static final int CAPACITY = 144;
    private final long[] pts = new long[CAPACITY];
    private int size;
    private long previous;
    private double rate;

    public void reset() {
        size = 0;
        rate = 0;
    }

    public double rate() { return rate; }

    public void add(long us) {
        long dt = us - previous;
        if (size != 0 && (dt < 7000 || dt > 50000)) reset();
        previous = us;
        if (size == CAPACITY) {
            System.arraycopy(pts, CAPACITY / 2, pts, 0, CAPACITY / 2);
            size = CAPACITY / 2;
        }
        pts[size++] = us;
        if (size < 24 || size % 4 != 0 || us - pts[0] < 900000) return;
        // Fit only the latest two seconds when the same decoder crosses a programme boundary.
        int first = Math.max(0, size - 120);
        while (us - pts[first] > 2100000) first++;
        int n = size - first;
        double middle = (n - 1) * 0.5;
        double sum = 0, cov = 0;
        for (int i = 0; i < n; i++) {
            double t = pts[first + i] - pts[first];
            cov += (i - middle) * t;
            sum += t;
        }
        double step = cov * 12.0 / (n * (n * n - 1.0));
        double candidate = Rates.canonical(1_000_000.0 / step);
        if (candidate == 0) {
            rate = 0;
            return;
        }
        double start = sum / n - middle * step;
        for (int i = 0; i < n; i++) {
            if (Math.abs((pts[first + i] - pts[first]) - start - i * step) > 1250) {
                rate = 0;
                return;
            }
        }
        rate = candidate;
    }
}
