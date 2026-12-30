package dev.cadence.core;

/**
 * Debounce HDMI resyncs. A missing measurement is different from ending playback.
 * The caller resets immediately on foreground app changes, screen-off and manual stop.
 */
public final class SwitchGate {
    private final long initialMs, changeMs, lostMs;
    private long since, lastSignal;
    private double candidate, selected;

    public SwitchGate(long initialMs, long changeMs, long lostMs) {
        this.initialMs = initialMs;
        this.changeMs = changeMs;
        this.lostMs = lostMs;
    }

    public void reset() {
        selected = candidate = 0;
        since = lastSignal = 0;
    }

    public double update(long nowMs, double fps) {
        return update(nowMs, fps, 0);
    }

    /** The caller may already have a history of continuous, measured presentation timestamps. */
    public double update(long nowMs, double fps, long stableMs) {
        double value = Rates.canonical(fps);
        if (value == 0) {
            candidate = 0;
            if (nowMs - lastSignal >= lostMs) selected = 0;
        } else {
            if (value != candidate || nowMs - lastSignal > 2500) {
                since = nowMs;
                candidate = value;
            }
            lastSignal = nowMs;
            long required = selected == 0 ? initialMs : changeMs;
            if (nowMs - since >= required || stableMs >= required) {
                selected = value;
            }
        }
        return selected;
    }
}
