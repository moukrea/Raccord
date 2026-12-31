package dev.cadence.tv;

/**
 * WindowManager can report the requested mode for one frame, return to the menu mode
 * while animating and only then settle. Count continuous time in the actual mode.
 */
final class DisplayWait {
    static final int WAIT = 0, READY = 1, TIMEOUT = 2;
    static final long SETTLE_MS = 2600, LIMIT_MS = 6200;
    private final long start;
    private long since = -1;

    DisplayWait(long start) { this.start = start; }

    int sample(long now, boolean matching) {
        if (now < start) return TIMEOUT;
        if (!matching) since = -1;
        else if (since < 0) since = now;
        if (since >= 0 && now - since >= SETTLE_MS) return READY;
        return now - start >= LIMIT_MS ? TIMEOUT : WAIT;
    }
}
