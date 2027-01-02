package dev.cadence.tv;

import dev.cadence.core.PrimeTabs;

import java.util.List;

/**
 * One outstanding move and one pending direction. An activation is never queued.
 * Wait for a new frame from Ignite after each move, even on a held remote key.
 */
final class PrimeFocus {
    static final int PUBLISH = 0, WAIT = 3;
    private static final long EARLIEST = 85, STABLE = 56, MAX_MOVE = 1400;
    private final PrimeTabs tabs;
    private final PrimeNavigation path;
    private long sent, changed, observed;
    private long skippedTones, lastTones, pendingTones, pendingSince;
    private int direction, queued, candidate, steps, previous, skipped, lastOffer;
    private boolean moving, hidden, protectedPage, settling;
    private boolean top, expanded, interruptedBar;
    private int heroSteps;
    private long uncertain;

    PrimeFocus(PrimeTabs tabs) {
        this.tabs = tabs;
        path = new PrimeNavigation(tabs);
    }

    void reset() {
        path.reset();
        moving = hidden = protectedPage = settling = false;
        direction = queued = candidate = skipped = steps = previous = lastOffer = 0;
        observed = uncertain = 0;
        skippedTones = lastTones = pendingTones = pendingSince = 0;
        heroSteps = 0;
        top = expanded = interruptedBar = false;
    }

    boolean busy() { return moving || settling; }
    boolean protectedPage() { return protectedPage; }
    boolean blocksSelection(long now) {
        return hidden || interruptedBar || busy() || queued != 0 || protectedPage && now - observed > 750;
    }

    private boolean disabled(PrimeMenu menu) {
        return tabs.filter && (menu.store || menu.channelFocused)
                || menu.selected >= 0 && !tabs.visible(menu.selected);
    }

    private static int position(PrimeMenu menu) {
        if (menu.store) return 14;
        if (menu.expanded) return menu.railIndex < 0 ? 13 : 20 + menu.railIndex;
        if (menu.channelFocused) return 12;
        if (menu.top()) return menu.selected + 2;
        return menu.rail ? 15 : 16;
    }

    private void start(int arrow, int before, long now) {
        previous = before;
        moving = true;
        candidate = 0;
        pendingTones = 0;
        sent = now;
        direction = arrow;
    }

    // True means the caller may send this arrow. The matching UP is handled by
    // the same owner as DOWN. Native repeats cannot outrun the visibility check.
    boolean arrow(PrimeMenu menu, int arrow, boolean repeat, long now) {
        if (interruptedBar && now - uncertain < MAX_MOVE) return false;
        if (busy()) {
            // Only a fresh sample can resolve a timeout. The last published
            // tab may still say Series while the app already highlights Sport.
            if (now - sent <= MAX_MOVE && (!repeat || direction == arrow)) queued = arrow;
            return false;
        }
        // A disabled category may briefly own native focus. Do not send an
        // arrow that could enter its page, even if a previous skip timed out.
        if (disabled(menu) && (menu.store ? Math.abs(arrow) == 1 : Math.abs(arrow) == 2)) return false;
        queued = 0;
        steps = heroSteps = 0;
        skipped = lastOffer;
        skippedTones = lastTones;
        moving = settling = false;
        if (path.key(menu,arrow,now)) return false;
        start(arrow,position(menu),now);
        return true;
    }

    // Discard any queued movement on Back, loss of a source or a change of window.
    void dismiss(long now) {
        boolean active = protectedPage || busy();
        reset();
        if (active) start(0,0,now);
    }

    private static PrimeGrid.Box selected(List<PrimeGrid.Box> boxes) {
        for (PrimeGrid.Box b : boxes) if (b.focused) return b;
        return null;
    }

    private static int location(PrimeGrid.Box offer) {
        return offer == null ? 0 : 1 + offer.left + PrimeGrid.W * offer.top;
    }

    private static int differences(long a, long b) {
        int n = 0;
        for (int i = 0; i < 16; i++, a >>>= 4, b >>>= 4) {
            if (Math.abs((int)(a & 15) - (int)(b & 15)) >= 3) n++;
        }
        return n;
    }

    private int skip(PrimeGrid.Box offer, boolean carousel, long sampled) {
        if (offer == null || direction == 0 || steps >= 6) return 0;
        int key = location(offer);
        // A promotional carousel can have two vertically stacked actions
        // inside exactly the same hero. Limit extra arrows to those actions.
        if (carousel && offer.detail) {
            if (++heroSteps > 2) return 0;
        } else if (skipped == key) {
            // A second offer can arrive at exactly the same coordinates.
            // Require a substantial change followed by a stable sample.
            // A moving thumbnail, loading frame or a hard edge is ambiguous.
            if (skippedTones == 0 || offer.tones == 0 || differences(skippedTones,offer.tones) < 8) {
                pendingTones = 0;
                return 0;
            }
            if (pendingTones == 0 || differences(pendingTones,offer.tones) > 1) {
                pendingTones = offer.tones;
                pendingSince = sampled;
                return WAIT;
            }
            if (sampled - pendingSince < STABLE) return WAIT;
        }
        skipped = key;
        skippedTones = offer.tones;
        // An expanded carousel is not a page. Go straight to its first shelf
        // or back to the tabs. Never issue Select, Play or a pointer tap.
        if (offer.detail || offer.secondary) {
            return direction == PrimeNavigation.UP ? PrimeNavigation.UP : PrimeNavigation.DOWN;
        }
        return direction;
    }

    int frame(PrimeMenu menu, List<PrimeGrid.Box> boxes, long sampled, long now) {
        int position = position(menu);
        PrimeGrid.Box offer = selected(boxes);
        boolean blocked = disabled(menu) || offer != null;
        if (moving && sampled - sent < EARLIEST) return WAIT;
        boolean horizontal = Math.abs(direction) == 1;
        boolean missingTabs = (top || path.crossingTabs()) && !menu.expanded && !menu.top()
                && (!moving || horizontal) && (menu.rail || path.crossingTabs());
        boolean missingRail = expanded && moving && Math.abs(direction) == 2 && !menu.expanded;
        boolean uncertainBar = missingTabs || missingRail;
        if (uncertainBar) {
            if (!interruptedBar) uncertain = now;
            interruptedBar = true;
            if (now - uncertain < 390 || moving && now - sent < MAX_MOVE) return WAIT;
        }
        interruptedBar = false;
        // A slow app can keep painting the outgoing highlight for many
        // frames. Never release a queued Down or OK on that stale highlight.
        if (moving && now - sent < MAX_MOVE) {
            if (path.crossingTabs() && (position == previous
                    || menu.selected < 0 && !menu.channelFocused)) return WAIT;
            if (position == previous && candidate != 0 &&
                    (menu.selected >= 0 || steps > 0 && (menu.expanded || menu.top()))) return WAIT;
            if (previous >= 20 && !horizontal && (position == previous || position == 13)
                    && now - sent < 620) return WAIT;
        }
        // Charge the move for time until the sample, not the time spent
        // scanning it. On a busy TV a valid focus change can arrive late.
        boolean progressed = position != previous && (menu.selected >= 0 || menu.store || menu.channelFocused);
        boolean timely = moving && progressed && sampled - sent <= MAX_MOVE;
        int next = path.step(menu, timely ? sampled : now);
        if (moving && !timely && now - sent > MAX_MOVE) {
            // A no-op arrow at the edge cannot trap the user or keep moving later.
            moving = false;
            queued = direction = 0;
            path.reset();
            next = 0;
        }
        if (moving && next == 0 && menu.store && tabs.filter && previous != position && steps == 0) {
            next = direction == PrimeNavigation.DOWN ? PrimeNavigation.DOWN : PrimeNavigation.UP;
        }
        if (offer == null) pendingTones = 0;
        if (moving && next == 0 && offer != null && !menu.expanded && menu.selected < 0
                && (previous != position || sampled - sent >= 210)) {
            next = skip(offer,menu.top(),sampled);
            if (next == WAIT) return WAIT;
        }
        if (next != 0 && steps < 8) {
            steps++;
            start(next,position,now);
            path.dispatched(now);
            return next;
        }
        if (moving) {
            // The very first sample often still shows the outgoing tab. Two
            // consistent observations exclude a single mid-animation frame.
            if (previous == position && (menu.selected >= 0 || blocked)
                    && now - sent < (blocked ? 620 : 260)) return WAIT;
            if (candidate != position) {
                candidate = position;
                changed = sampled;
                return WAIT;
            }
            if (sampled - changed < STABLE) return WAIT;
            moving = false;
        }
        boolean leaving = protectedPage && !menu.rail && boxes.isEmpty();
        if (leaving && !settling) {
            settling = true;
            sent = now;
            return WAIT;
        }
        if (leaving && sampled - sent < 165) return WAIT;
        settling = false;
        hidden = blocked;
        top = menu.top();
        expanded = menu.expanded;
        lastOffer = location(offer);
        lastTones = offer == null ? 0 : offer.tones;
        skippedTones = pendingTones = 0;
        // Stable tabs and rail items change only after a directional move,
        // which immediately disables selection. A carousel or tile can change
        // under the cursor, so its original sample deadline remains strict.
        boolean stationary = menu.expanded || menu.selected >= 0;
        observed = stationary ? Math.min(sampled + 540, now) : sampled;
        protectedPage = menu.rail || !boxes.isEmpty();
        direction = steps = skipped = 0;
        if (!protectedPage) queued = 0;
        return PUBLISH;
    }

    int takeQueued(PrimeMenu menu, long now) {
        int arrow = queued;
        queued = 0;
        return arrow != 0 && !hidden && arrow(menu,arrow,false,now) ? arrow : 0;
    }
}
