package dev.cadence.tv;

import java.lang.ref.WeakReference;

/**
 * One short selection of a stable, included Play button. All calls are on the menu's UI thread.
 * A fresh guard is used on return. Only the single-use press can cross the preparation screen.
 */
final class PrimeResume {
    private static final long FRESH_MS = 540;
    private static final long MAX_PRESS_MS = 480;
    private static final long MAX_START_MS = 3000;
    private static final long MAX_RETURN_MS = 13000;
    static final long CONFIRM_MS = 1500;

    static final class Press {
        private final WeakReference<Object> menu;
        final PrimeAction action;
        final int key;
        final long time;
        private boolean used;

        private Press(Object source, PrimeAction action, int key, long time) {
            menu = new WeakReference<>(source);
            this.action = action;
            this.key = key;
            this.time = time;
        }
    }

    private PrimeAction current;
    private Object source;
    private long first, latest, previous, down;
    private int key;
    private Press pressed, checking;
    private long after;
    private boolean stable;

    void clear() {
        current = null;
        source = null;
        pressed = checking = null;
        stable = false;
        previous = -1;
        key = 0;
    }

    /** Invalidate the old frame on navigation. An already selected button can naturally disappear. */
    void observe(Object menu, PrimeAction action, long sampled, long now) {
        if (pressed != null && now - pressed.time > MAX_START_MS) clear();
        if (menu == null || action == null || sampled > now || now - sampled > FRESH_MS) {
            current = null;
            source = null;
            stable = false;
            return;
        }
        if (menu != source || !action.same(current) || sampled < latest || sampled - latest > FRESH_MS) {
            previous = -1;
            stable = false;
            first = sampled;
        } else if (sampled - first >= 110) {
            previous = stable ? latest : -1;
            stable = true;
        }
        current = action;
        source = menu;
        latest = sampled;
    }

    /** Only the remote's unmodified initial OK or Enter can reach this method. */
    void down(Object menu, int code, long time, long now) {
        // A remote event can wait behind a PixelCopy completion on the main
        // thread. Still require two matching observations before the press
        // and reject any intervening difference, including a newer sample.
        long before = time >= latest ? latest : previous;
        PrimeAction match = stable && source == menu && before >= 0 && time >= before
                && time - before <= FRESH_MS && now >= latest && now >= time
                && now - time <= FRESH_MS ? current : null;
        boolean busy = key != 0 || pressed != null || checking != null;
        clear();
        if (busy || match == null || menu == null || code == 0) return;
        down = time;
        key = code;
        pressed = new Press(menu, match, code, time);
    }

    void up(int code, long time, long now) {
        if (key == 0 || code != key || time != down || now < time || now - time > MAX_PRESS_MS) clear();
        key = 0;
    }

    Press take(long now) {
        Press p = pressed;
        boolean released = key == 0;
        clear();
        return released && p != null && now >= p.time && now - p.time <= MAX_START_MS ? p : null;
    }

    /** Start two new comparisons only once the requested mode has settled. */
    boolean begin(Press p, long now) {
        clear();
        if (p == null || p.used) return false;
        p.used = true;
        if (now < p.time || now - p.time > MAX_RETURN_MS) return false;
        checking = p;
        after = now;
        return true;
    }

    boolean checking() { return checking != null; }

    /** Negative for a manual retry, zero for another frame, or the one allowed key. */
    int verify(Object menu, PrimeAction action, long sampled, long now) {
        Press p = checking;
        if (p == null) return -1;
        if (menu == null || menu != p.menu.get() || sampled < after || sampled > now
                || now - after > CONFIRM_MS
                || now - p.time > MAX_RETURN_MS || !p.action.same(action)) {
            clear();
            return -1;
        }
        if (now - sampled > 230) {
            // A cold menu worker may finish its first copy late. It cannot count
            // as either comparison. Still require two fresh matches by the same
            // deadline, and abandon a confirmation already in progress.
            if (source == null) return 0;
            clear();
            return -1;
        }
        observe(menu, action, sampled, now);
        if (!stable) return 0;
        clear();
        return p.key;
    }
}
