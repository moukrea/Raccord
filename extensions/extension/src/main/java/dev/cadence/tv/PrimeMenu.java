package dev.cadence.tv;

import dev.cadence.core.PrimeTabs;

/** Geometry of Ignite's catalogue chrome. No image, title or text leaves a scan. */
final class PrimeMenu {
    private static final int W = PrimeGrid.W;
    static final PrimeMenu NONE = new PrimeMenu(0, -1, false, false, false);
    final int end, selected, channelLeft, subscriptions;
    final boolean channelFocused;
    final boolean rail, expanded, store;

    private PrimeMenu(int end, int selected, boolean rail, boolean expanded, boolean store) {
        this(end, selected, rail, expanded, store, 0, 0, false);
    }

    private PrimeMenu(int end, int selected, boolean rail, boolean expanded, boolean store,
            int channelLeft, int subscriptions, boolean channelFocused) {
        this.end = end;
        this.selected = selected;
        this.rail = rail;
        this.expanded = expanded;
        this.store = store;
        this.channelLeft = channelLeft;
        this.subscriptions = subscriptions;
        this.channelFocused = channelFocused;
    }

    boolean top() { return end > 0; }

    private static int light(int pixel) {
        return ((pixel >>> 16 & 255) + (pixel >>> 8 & 255) + (pixel & 255)) / 3;
    }

    private static boolean icon(int[] p, int y) {
        int n = 0;
        for (int j = y - 8; j <= y + 8; j++) {
            for (int x = 38; x <= 56; x++) {
                int i = j * W + x;
                if ((p[i] >>> 24) > 160 && Math.abs(light(p[i]) - light(p[i - 1])) >= 32) n++;
            }
        }
        return n > 22;
    }

    private static boolean pill(int[] p, int x, int y, int w, int h, boolean prime) {
        int n = 0, hits = 0;
        for (int row = y; row < y + h; row += h - 1) {
            for (int i = x; i < x + w; i += 3) {
                int color = p[row * W + i];
                int r = color >>> 16 & 255, g = color >>> 8 & 255, b = color & 255;
                if (r > 207 && g > 207 && b > 207 || prime && r < 43 && g > 89 && g < 166 && b > 221) hits++;
                n++;
            }
        }
        return n > 5 && hits * 10 >= 9 * n;
    }

    // The thin divider just before Prime spans the full height of the text, unlike a glyph.
    private static int divider(int[] p) {
        for (int x = 322; x < 640; x++) {
            int n = 0;
            for (int y = 42; y < 62; y++) {
                int i = W * y + x;
                if (light(p[i]) > Math.max(light(p[i - 3]), light(p[i + 3])) + 13) n++;
                else if (y - 42 - n >= 2) break;
            }
            if (n >= 18 && light(p[39 * W + x]) < light(p[43 * W + x]) - 9
                    && light(p[65 * W + x]) < light(p[61 * W + x]) - 7) return x;
        }
        return 0;
    }

    private static boolean glyph(int[] p, int x) {
        int n = 0;
        for (int y = 42; y < 64; y++) {
            int i = W * y + x;
            if ((p[i] >>> 24) > 160 && Math.abs(light(p[i]) - light(p[i - W])) > 13 && ++n >= 2) return true;
        }
        return false;
    }

    // Split runs of glyphs at inter-tab spaces. Different languages have different label widths.
    private static int groups(int[] p, int start, int end, int[] bounds, int from, int gap) {
        int i = from, last = start - gap - 1;
        for (int x = start; x < end; x++) {
            if (!glyph(p, x)) continue;
            if (x - last > gap) {
                if (i == PrimeTabs.COUNT) return i; // Hero artwork can extend behind the last tab.
                bounds[2 * i++] = x;
            }
            bounds[2 * i - 1] = x + 1;
            last = x;
        }
        return i;
    }

    // Three hollow squares and a plus identify the Subscriptions icon in either polarity.
    // A provider shortcut can be inserted between Prime and this icon.
    private static int subscriptionIcon(int[] p, int split) {
        for (int x = split + 68; x < Math.min(W - 190, split + 430); x++) {
            for (int y = 43; y <= 45; y++) {
                int k = y * W + x;
                int delta = light(p[k + 3]) - light(p[k + 3 * W + 3]);
                if (Math.abs(delta) < 70) continue;
                int direction = delta > 0 ? 1 : -1;
                if (square(p, k, direction) && square(p, k + 9, direction)
                        && square(p, k + 9 * W, direction)) {
                    int mid = k + 12 * W + 12;
                    if ((light(p[mid]) - light(p[mid - 3 * W - 3])) * direction > 65) return x;
                }
            }
        }
        return 0;
    }

    private static boolean square(int[] p, int k, int direction) {
        int centre = light(p[k + 3 * W + 3]);
        int hits = 0;
        for (int i = 2; i <= 4; i++) {
            if ((light(p[k + i]) - centre) * direction > 55) hits++;
            if ((light(p[k + 6 * W + i]) - centre) * direction > 55) hits++;
            if ((light(p[k + W * i]) - centre) * direction > 55) hits++;
            if ((light(p[k + W * i + 6]) - centre) * direction > 55) hits++;
        }
        return hits >= 9;
    }

    private static boolean channelPill(int[] p, int left, int right) {
        if (right - left < 40) return false;
        int reference = light(p[38 * W + left + 9]);
        if (reference < 23 || reference > 85) return false;
        int hits = 0, count = 0;
        for (int x = left + 8; x < right - 7; x += 3) {
            count++;
            if (Math.abs(light(p[38 * W + x]) - reference) <= 3
                    && Math.abs(light(p[65 * W + x]) - reference) <= 3
                    && Math.abs(light(p[34 * W + x]) - reference) > 5) hits++;
        }
        return hits * 4 > count * 3;
    }

    static PrimeMenu scan(int[] p) {
        if (p == null || p.length != W * PrimeGrid.H || !icon(p, 360)) return NONE;
        boolean expanded = icon(p, 312) && icon(p, 408) && icon(p, 456) && icon(p, 504);
        if (expanded) return new PrimeMenu(0, -1, true, true, pill(p, 35, 440, 26, 31, false));
        boolean rail = icon(p, 321) && icon(p, 397) && icon(p, 436);
        if (!rail) return NONE;
        int split = divider(p);
        if (split != 0) {
            int[] bounds = new int[PrimeTabs.COUNT * 2];
            if (groups(p, 91, split - 3, bounds, 0, 12) == PrimeTabs.PRIME) {
                int icon = subscriptionIcon(p, split);
                boolean extra = icon > split + 118;
                if (icon != 0) {
                    bounds[10] = split + 22;
                    bounds[11] = split + 59;
                    bounds[12] = icon;
                    bounds[13] = icon + 130;
                } else if (groups(p, split + 10, split + 365, bounds, PrimeTabs.PRIME, 12)
                        != PrimeTabs.COUNT) return new PrimeMenu(0, -1, true, false, false);
                int selected = -1;
                for (int i = 0; i < PrimeTabs.COUNT; i++) {
                    int left = bounds[2 * i], width = bounds[2 * i + 1] - left;
                    if (width < 16 || width > 232) return new PrimeMenu(0, -1, true, false, false);
                    if (pill(p, left + 6, 38, width - 12, 28, i == PrimeTabs.PRIME)) selected = i;
                }
                // Include translated text and the focus pill even on an illustrated background.
                int end = icon == 0 ? Math.max(bounds[13] + 12, split + 363) : icon + 162;
                int left = extra ? split + 76 : 0;
                return new PrimeMenu(end, selected, true, false, false, left, icon,
                        extra && selected < 0 && channelPill(p, left, icon - 11));
            }
        }
        return new PrimeMenu(0, -1, true, false, false);
    }
}
