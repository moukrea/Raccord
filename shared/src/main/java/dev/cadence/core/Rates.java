package dev.cadence.core;

/** Rates are kept separate even if an HDMI menu displays them rounded to an integer. */
public final class Rates {
    public static final double FILM = 24000.0 / 1001;
    public static final double NTSC = 30000.0 / 1001;
    private static final double[] STANDARD = {
        FILM, 24, 25, NTSC, 30, 2 * FILM, 48, 50, 2 * NTSC, 60, 100, 4 * NTSC, 120
    };

    private Rates() {}

    /** 0 means no reliable match. Reject invented, non-finite and out-of-range values. */
    public static double canonical(double value) {
        for (double rate : STANDARD) {
            if (Math.abs(value - rate) <= rate * 0.00036) return rate;
        }
        return 0;
    }

    public static boolean matches(double hz, double fps) {
        double base = canonical(fps);
        if (base == 0 || !(hz > 0) || hz > 1000) return false;
        int n = (int) Math.round(hz / base);
        return n > 0 && Math.abs(hz - n * base) <= hz * 0.00036;
    }

    public static final class Mode {
        public final int id, width, height;
        public final double hz;

        public Mode(int id, int width, int height, double hz) {
            this.id = id;
            this.width = width;
            this.height = height;
            this.hz = hz;
        }

        @Override public String toString() {
            return width + "x" + height + " @ " + (float) hz + " Hz (#" + id + ")";
        }
    }

    /**
     * Return null when the screen advertises no compatible mode at the baseline resolution.
     * Always prefer an already compatible baseline, including an exact integer multiple.
     */
    public static Mode select(Mode baseline, Mode[] modes, double fps) {
        double base = canonical(fps);
        if (base == 0 || baseline == null) return null;
        if (matches(baseline.hz, base)) return baseline;
        Mode best = null;
        double score = Double.POSITIVE_INFINITY;
        // TV material usually has a 50 or 59.94/60 Hz mode, with a smoother UI than 25/30.
        double ideal = base == 25 || base == NTSC || base == 30 ? base * 2 : base;
        for (Mode m : modes) {
            if (m.id <= 0 || m.width != baseline.width || m.height != baseline.height
                    || !matches(m.hz, base)) continue;
            double distance = Math.abs(m.hz - ideal);
            if (distance < score) {
                best = m;
                score = distance;
            }
        }
        return best;
    }
}
