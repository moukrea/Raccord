package dev.cadence.tv;

import dev.cadence.core.PrimeTabs;

/** Navigation over hidden categories using directional moves only. Wait for each focus change. */
final class PrimeNavigation {
    static final int LEFT = -1, RIGHT = 1, UP = -2, DOWN = 2;
    private static final long STEP_MS = 1400;
    private final PrimeTabs tabs;
    private int direction, goal = -1, from = -1, last = -1;
    private long until;
    private boolean store;

    PrimeNavigation(PrimeTabs tabs) { this.tabs = tabs; }

    void reset() {
        direction = 0;
        from = goal = -1;
        store = false;
        until = 0;
    }

    // A horizontal move is unresolved until we actually see the destination
    // pill. A fading divider or the carousel underneath is not a destination.
    boolean crossingTabs() { return goal >= 0 && Math.abs(direction) == 1; }

    void dispatched(long now) {
        if (direction != 0) until = now + STEP_MS;
    }

    boolean key(PrimeMenu menu, int arrow, long now) {
        reset();
        direction = arrow;
        until = now + STEP_MS;
        last = -1;
        int i = menu.selected;
        if (menu.channelFocused && arrow == RIGHT && !tabs.visible(PrimeTabs.SUBSCRIPTIONS)) {
            reset();
            return true;
        }
        if (!tabs.filter && menu.channelLeft != 0 && (i == PrimeTabs.PRIME && arrow == RIGHT
                || i == PrimeTabs.SUBSCRIPTIONS && arrow == LEFT)) {
            reset();
            return false;
        }
        if (i < 0 || Math.abs(arrow) != 1) return false;
        goal = tabs.next(i, arrow);
        if (goal < 0 && arrow == RIGHT) {
            reset();
            return true;
        }
        from = i;
        return false;
    }

    int step(PrimeMenu menu, long now) {
        if (now > until) reset();
        if (menu.channelFocused) {
            if (!tabs.filter) { last = -1; reset(); return 0; }
            if (from == PrimeTabs.COUNT) return 0;
            from = last = PrimeTabs.COUNT;
            goal = tabs.next(PrimeTabs.SUBSCRIPTIONS, LEFT);
            direction = LEFT;
            until = now + STEP_MS;
            return LEFT;
        }
        if (menu.expanded) {
            // A single frame during the animation can resemble the expanded rail.
            // Keep the edge move until the next real press or until the timer runs out.
            if (direction == LEFT && goal < 0 && from == PrimeTabs.HOME) return 0;
            if (Math.abs(direction) == 1 && goal >= 0) return 0;
            if (Math.abs(direction) == 1) reset();
            last = -1;
            if (tabs.filter && menu.store && !store && Math.abs(direction) == 2) {
                store = true;
                return direction;
            }
            return 0;
        }
        int i = menu.selected;
        if (i < 0) return 0;
        if (i == goal || (tabs.visible(i) && goal < 0 && direction != LEFT)) {
            last = i;
            reset();
            return 0;
        }
        if (i == from) return 0;
        if (goal < 0 && direction != LEFT) {
            if (tabs.visible(i) || i == last) return 0;
            goal = i == PrimeTabs.HOME ? tabs.start : tabs.next(i, LEFT);
            if (goal == -1) goal = tabs.next(i, RIGHT);
            direction = goal > i ? RIGHT : LEFT;
        }
        if (Math.abs(direction) != 1) return 0;
        if (goal != -1 && direction * (goal - i) <= 0) { reset(); return 0; }
        // A multi-tab skip can span several slow menus. A newly reached
        // intermediate tab gets the same deadline as the first move.
        from = last = i;
        dispatched(now);
        return direction;
    }
}
