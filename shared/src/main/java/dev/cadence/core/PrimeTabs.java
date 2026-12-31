package dev.cadence.core;

/** Shared between the settings screen and the TV copy. Positions match Prime's top bar. */
public final class PrimeTabs {
    public static final int HOME = 0, FILMS = 1, SERIES = 2, SPORT = 3, LIVE = 4, PRIME = 5, SUBSCRIPTIONS = 6;
    public static final int COUNT = 7;
    public static final int ALL = (1 << COUNT) - 1;
    public final boolean filter;
    public final int hidden, start;

    public PrimeTabs(boolean filter, int hidden, int start) {
        this.filter = filter;
        int mask = (hidden & ALL) | (filter ? 1 << SUBSCRIPTIONS : 0);
        // Keep a way out after a corrupted preference or when the filter takes the last tab.
        if (mask == ALL) mask &= ~(1 << PRIME);
        this.hidden = mask;
        this.start = visible(HOME) ? HOME : visible(start) ? start : visible(PRIME) ? PRIME
                : Integer.numberOfTrailingZeros(~mask);
    }

    public boolean visible(int tab) {
        return tab >= 0 && tab < COUNT && (hidden & (1 << tab)) == 0;
    }

    public boolean enabled() { return hidden != 0; }

    /** Return -1 at an edge. Never manufacture a click to activate a page. */
    public int next(int from, int direction) {
        if (from < 0 || from >= COUNT || (direction != 1 && direction != -1)) return -1;
        for (int i = from + direction; i >= 0 && i < COUNT; i += direction) {
            if (visible(i)) return i;
        }
        return -1;
    }

    public boolean needsChoice(int tab) {
        return visible(tab) && (tab == start || tab == HOME);
    }
}
