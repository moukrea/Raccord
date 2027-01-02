package dev.cadence.tv;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Inspects the menu layer only, at a constant 1280 × 720 sampling resolution.
 * No fonts, programme titles, account data or reference images are needed.
 * Match the bag's handle, body and negative space, then a supported card position.
 */
final class PrimeGrid {
    static final int W = 1280, H = 720;

    static final class Box {
        final int left, top, right, bottom;
        final boolean focused;
        final boolean detail;
        final boolean secondary;
        final Layout layout;
        final int cardX, cardY;
        final long tones;

        Box(int x, int y, int w, int h, boolean focus, boolean detail) {
            this(x, y, w, h, focus, detail, false);
        }

        private Box(int x, int y, int w, int h, boolean focus, boolean detail, boolean secondary) {
            this(x, y, w, h, focus, detail, secondary, null, 0);
        }

        private Box(int x, int y, int w, int h, boolean focus, boolean detail, boolean secondary, Layout layout,
                long tones) {
            left = Math.max(0, x);
            top = Math.max(0, y);
            right = Math.min(W, x + w);
            bottom = Math.min(H, y + h);
            focused = focus;
            this.detail = detail;
            this.secondary = secondary;
            this.layout = layout;
            this.tones = tones;
            cardX = x + 1;
            cardY = y + 2;
        }

        boolean contains(float x, float y) {
            return x >= left && x < right && y >= top && y < bottom;
        }
    }

    static final class Layout {
        final int[] columns;
        final int width, height, dx, dy, size;
        Layout(int w, int h, int dx, int dy, int size, int... columns) {
            this.columns = columns;
            this.width = w;
            this.height = h;
            this.dx = dx;
            this.dy = dy;
            this.size = size;
        }

        // A rank numeral is part of the same tile, including when its poster moves.
        int inset() { return this == RANKING ? 96 : 0; }
        boolean search() { return this == SEARCH || this == DISCOVER; }
        boolean feature() { return this == POSTERS || this == FEATURED || this == LARGE || this == CHANNELS; }
        boolean sports() { return this == LANDSCAPE; }
    }

    // Offsets are relative to the lower left of the card. Only layouts seen in the TV UI.
    static final Layout LANDSCAPE = new Layout(256,144,14,18,14, 96,373,651,928,1205);
    private static final Layout RANKING = new Layout(224,126,12,16,12, 192,536,880,1224);
    private static final Layout POSTERS = new Layout(256,384,14,18,14, 500,776,1052);
    private static final Layout FEATURED = new Layout(256,384,14,18,14, 803,1083);
    private static final Layout LARGE = new Layout(683,384,31,32,11, 96);
    private static final Layout SEARCH = new Layout(256,144,14,18,14, 408,684,960,1236);
    private static final Layout DISCOVER = new Layout(224,126,12,16,12, 408,653,898,1143);
    private static final Layout CHANNELS = new Layout(256,144,14,18,14, 379,659,939,1219);
    private static final Layout[] LAYOUTS = {LANDSCAPE, CHANNELS, SEARCH, DISCOVER, RANKING, POSTERS, FEATURED, LARGE};
    private static final Layout[] SEARCH_LAYOUTS = {SEARCH, DISCOVER};

    private static int red(int c) { return (c >>> 16) & 255; }

    private static boolean gold(int c) {
        int r = red(c), g = (c >>> 8) & 255, b = c & 255;
        return (c >>> 24) > 160 && r >= 35 && g * 100 >= 73 * r &&
                g <= r && b * 100 < g * 63;
    }

    private static boolean white(int c) {
        return (c >>> 24) > 160 && red(c) > 165 && ((c >>> 8) & 255) > 165 && (c & 255) > 165;
    }

    private static boolean dark(int c) {
        return red(c) < 33 && ((c >>> 8) & 255) < 38 && (c & 255) < 50;
    }

    private static int count(int[] p, int start, int end) {
        int n = 0;
        for (int i = start; i <= end; i++) if (gold(p[i])) n++;
        return n;
    }

    // A solid yellow rectangle, artwork, a coloured channel logo or a price alone is insufficient.
    private static boolean bag(int[] p, int x, int y, int size) {
        int i = y * W + x;
        int half = size / 2;
        int mid = p[i + W * 2];
        if (!gold(mid)) return false;
        int r = red(mid), g = (mid >>> 8) & 255;
        if (100 * g < 78 * r || 100 * g > 96 * r || 100 * (mid & 255) > 48 * g) return false;
        int lower = count(p, i + W - half + 2, i + W + half - 2)
                + count(p, i + 3 * W - half + 2, i + 3 * W + half - 2);
        if (lower < (2 * half - 3) * 2 - 3) return false;
        int top = i - half * W;
        int crown = count(p, top - 3, top + 3) + count(p, top + W - 3, top + W + 3)
                + count(p, top + 2 * W - 3, top + 2 * W + 3);
        if (crown < 2 || crown > 17) return false;
        int stem = count(p, top - 3, top + 3) + count(p, top + W - 3, top + W + 3);
        if (stem < 2 || stem > 12) return false;
        // The small handle stands up above two clear shoulders.
        int shoulder = count(p, top + W - half, top + W - 4) + count(p, top + W + 4, top + W + half);
        if (shoulder > 3) return false;
        int outline = 0;
        int foot = i + (half + 2) * W;
        for (int d = -half + 2; d <= half - 2; d++) {
            if (gold(p[foot + d])) outline++;
            if (gold(p[i + d * W - half - 2])) outline++;
            if (gold(p[i + d * W + half + 2])) outline++;
        }
        if (outline > half * 2) return false;
        int sides = 0;
        for (int d = -2; d <= 1; d++) {
            if (gold(p[i + d * W - half + 1])) sides++;
            if (gold(p[i + d * W + half - 1])) sides++;
        }
        return sides >= 4;
    }

    private static boolean border(int[] p, int left, int width, int y) {
        if (y <= 1 || y >= H - 2) return false;
        int total = 0, light = 0;
        for (int x = left + 16; x < Math.min(W, left + width - 16); x += 8) {
            total++;
            int i = y * W + x;
            if (white(p[i]) && (dark(p[i - 2 * W]) || dark(p[i + 2 * W]))) light++;
        }
        return total >= 9 && 5 * light >= 4 * total;
    }

    static boolean focused(int[] p, int x, int top, int width, int bottom) {
        for (int d = 2; d <= 6; d++) {
            if (border(p, x, width, top - d) || border(p, x, width, bottom + d)) return true;
        }
        return false;
    }

    // Prime sometimes scrolls a shelf under a fixed focus ring. Compare
    // sixteen coarse brightness levels well inside that ring. A clipped
    // card has too little information to authorize another arrow.
    private static long tones(int[] p, int x, int y, Layout layout) {
        if (x < 0 || y < 0 || x + layout.width > W || y + layout.height > H) return 0;
        long result = 0;
        for (int i = 1; i <= 4; i++) {
            int row = (y + i * layout.height / 5) * W;
            for (int j = 1; j <= 4; j++) {
                int centre = row + x + j * layout.width / 5;
                int sum = 0;
                for (int dy = -3; dy <= 3; dy += 3) {
                    for (int dx = -3; dx <= 3; dx += 3) {
                        int c = p[centre + dy * W + dx];
                        sum += 3 * red(c) + 4 * (c >>> 8 & 255) + (c & 255);
                    }
                }
                result = (result << 4) | (1 + sum / (9 * 8 * 18));
            }
        }
        return result;
    }

    private static boolean gap(int[] p, int left, int bottom, int width, int height) {
        int total = 0, dark = 0;
        for (int y = Math.max(0, bottom - height + 10); y < Math.min(H, bottom - 6); y += 9) {
            total++;
            if (dark(p[y * W + left - 8])) dark++;
            if (left + width + 8 < W) {
                total++;
                if (dark(p[y * W + left + width + 8])) dark++;
            }
        }
        if (total < 2 || 3 * dark < 2 * total) return false;
        int top = bottom - height;
        // A poster can itself contain a yellow shape. Check the horizontal gutters as well.
        int gapY = bottom + 7 < H ? bottom + 7 : top - 7;
        if (gapY < 0 || gapY >= H) return false;
        int matched = 0, sampled = 0;
        for (int x = left + 9; x < Math.min(W, left + width - 9); x += 7) {
            sampled++;
            if (dark(p[gapY * W + x])) matched++;
        }
        return sampled >= 5 && matched * 5 >= sampled * 4;
    }

    private static boolean near(int[] p, int x, int y, int size) {
        if (y < 10 || y >= H - 10) return false;
        return bag(p,x,y,size) || bag(p,x - 1,y,size) || bag(p,x + 1,y,size);
    }

    private static boolean range(int[] p, int x, int low, int high) {
        for (int y = low; y <= high; y++) if (near(p,x,y,11)) return true;
        return false;
    }

    static List<Box> scan(int[] p) {
        return scan(p, PrimeMenu.scan(p));
    }

    static List<Box> scan(int[] p, PrimeMenu menu) {
        if (p == null || p.length != W * H) return Collections.emptyList();
        List<Box> result = new ArrayList<>();
        boolean paidSelection = false, paidSearch = false;
        for (Layout layout : keyboard(p) ? SEARCH_LAYOUTS : LAYOUTS) {
            for (int x : layout.columns) {
                for (int y = 10; y < H - 10; y++) {
                    if (!near(p, x + layout.dx, y, layout.size)) continue;
                    int first = y;
                    while (y < first + 5 && near(p,x + layout.dx,y+1,layout.size)) y++;
                    y = (first + y + 1) / 2;
                    int bottom = y + layout.dy, top = bottom - layout.height;
                    if ((layout == SEARCH || layout == DISCOVER) && bottom < 215) continue;
                    // The first result starts at x=408 in both grids. Its badge can match
                    // either template. An aligned second, narrower card resolves the width.
                    if (layout == SEARCH && x == 408 && discoverRow(p, y)) continue;
                    if (Math.abs(bottom - 552) < 6) { bottom = 552; top = bottom - layout.height; }
                    if (Math.abs(bottom - 534) < 5 && layout == RANKING) { bottom = 534; top = 408; }
                    boolean focus = focused(p, x, top, layout.width, bottom);
                    if (!focus && !gap(p, x, bottom, layout.width, layout.height)) {
                        // Numerals in a Top 10 row fill its left gutter.
                        if (layout != RANKING || Math.abs(bottom - 534) > 3 ||
                                !near(p,204,518,12) || !near(p,548,518,12)) continue;
                    }
                    if (layout == LARGE && !focus && (top > 0 ||
                            (!near(p,1097,y+14,14) && !near(p,817,y+14,14)))) continue;
                    // Sports listings put a title and kickoff time below the thumbnail.
                    // Only include the caption when both caption lines and the gap are present.
                    int extra = layout == LANDSCAPE && caption(p, x, bottom) ? 54 : 0;
                    Box box = new Box(x - 1, top - 2, layout.width + 2, layout.height + 4 + extra,
                            focus, false, false, layout, focus ? tones(p,x,top,layout) : 0);
                    boolean overlaps = false;
                    for (Box b : result) {
                        if (b.left < box.right && box.left < b.right && b.top < box.bottom && box.top < b.bottom) {
                            overlaps = true;
                            break;
                        }
                    }
                    if (overlaps) continue;
                    result.add(box);
                    if (focus && (layout == LANDSCAPE || layout == RANKING) && Math.abs(top - 408) <= 6) {
                        paidSelection = true;
                    }
                    if (focus && (layout == SEARCH || layout == DISCOVER) && top >= 270 && top <= 378) {
                        paidSearch = true;
                    }
                    y += layout.height - 1;
                }
            }
        }
        // Only remove a synopsis if both a focused, paid card and its separate price marker agree.
        if (paidSelection && range(p,104,311,322)) {
            result.add(new Box(80,0,1200,365,false,true));
        }
        if (paidSearch && range(p,416,128,265)) {
            result.add(new Box(398,0,882,272,false,true));
        }
        if (menu.top()) {
            boolean expanded = menu.selected < 0;
            boolean promotion = menu.selected == 6 || menu.selected != 5 && (expanded
                    ? range(p,102,518,545) || (carousel(p, 534) && !included(p, true))
                    : sale(p) || ((carousel(p, 405) || carousel(p, 393)) && !included(p, false)));
            if (promotion) {
                int bottom = expanded ? 570 : 414;
                result.removeIf(b -> b.top < bottom);
                result.add(new Box(76,80,W - 76,bottom - 80,expanded,true));
            }
        } else if (result.isEmpty() && range(p,102,525,535) && hero(p)) {
            // An expanded carousel promotion has a price marker and a white action in the left column.
            result.add(new Box(80,86,1200,475,true,true));
        }
        // Never darken a page wholesale on an unrecognised layout.
        if (result.size() > 25) return Collections.emptyList();
        return result;
    }

    // Both controls share a fixed slot on the supported episode page. Never
    // infer a paid offer from the mere presence of a second action.
    static Box adFree(int[] p, PrimeLabel labels) {
        if (p == null || p.length != W * H || labels == null) return null;
        boolean focus = white(p[604 * W + 105]);
        if (focus != white(p[604 * W + 376])) return null;
        if (focus && white(p[544 * W + 105])) return null;
        for (int x = 110; x <= 370; x += 16) {
            if (white(p[590 * W + x]) != focus || white(p[618 * W + x]) != focus) return null;
        }
        if (!labels.adFree(p, focus)) return null;
        return new Box(96,584,290,42,focus,false,true);
    }

    /** Stronger evidence for a menu with a retained player. A hero or a single marker is ambiguous. */
    static boolean hasMarkedRow(List<Box> boxes) {
        for (Box a : boxes) {
            if (a.detail || a.right - a.left < 190 || a.bottom - a.top < 105) continue;
            for (Box b : boxes) {
                if (b.detail || b.left < a.right || b.right - b.left < 190) continue;
                if (Math.abs(a.top - b.top) <= 3 && Math.abs(a.bottom - b.bottom) <= 3) return true;
            }
        }
        return false;
    }

    static boolean caption(int[] p, int left, int bottom) {
        if (bottom < 0 || bottom + 52 >= H || W - left < 60) return false;
        // A shelf heading followed immediately by the next row of images can
        // resemble a two-line caption. The inter-card gap must extend to its foot.
        if (left + 256 < W && !dark(p[(bottom + 51) * W + left - 6])) return false;
        int next = 0;
        for (int x = left + 6; x < Math.min(W,left + 238); x += 6) {
            if (!dark(p[(bottom + 50)*W+x]) && !dark(p[(bottom + 52)*W+x])) next++;
        }
        if (next >= 20) return false;
        // The last thumbnail can be clipped and its caption fades to the right.
        // Inspect only the visible columns, still requiring both lines and a gap.
        int width = Math.min(100, W - left);
        int title = 0, date = 0;
        for (int dy = 9; dy <= 51; dy++) {
            int row = (bottom + dy) * W + left;
            int threshold = width < 100 && dy >= 39 ? 56 : 102;
            int lit = 0;
            for (int x = 0; x < width; x++) {
                int c = p[row + x];
                if (red(c) > threshold && (c >>> 8 & 255) > threshold && (c & 255) > threshold) lit++;
            }
            if (lit < 6) continue;
            if (dy < 15 || lit * 100 > width * 78) return false;
            if (dy >= 18 && dy <= 32) title++;
            if (dy >= 39 && dy <= 50) date++;
        }
        return title >= 6 && date >= 4;
    }

    private static boolean carousel(int[] p, int y) {
        // The active dot in Prime's carousel is a small white dash below the actions.
        int run = 0;
        for (int x = 555; x <= 725; x++) {
            int i = y * W + x;
            if (white(p[i]) && white(p[i + W]) && !white(p[i - 6 * W]) && !white(p[i + 6 * W])) run++;
            else {
                if (run >= 10 && run <= 17) return true;
                run = 0;
            }
        }
        return false;
    }

    private static boolean keyboard(int[] p) {
        // Search has six columns of keys. Two different tile widths share some badge positions.
        // A sports synopsis can coincidentally align with three rows. Require a
        // repeating grid across the whole keyboard, allowing for focus and accents.
        int keys = 0, rows = 0;
        for (int row = 0; row < 5; row++) {
            int columns = 0;
            for (int col = 0; col < 6; col++) {
                int x = 118 + 44 * col, y = 124 + 45 * row;
                int edges = 0;
                for (int j = y - 9; j <= y + 9; j++) {
                    for (int i = x - 6; i <= x + 6; i++) {
                        int k = j * W + i;
                        if (Math.abs(red(p[k]) - red(p[k - 1])) > 55) edges++;
                    }
                }
                if (edges > 7) columns++;
            }
            if (columns >= 4) rows++;
            keys += columns;
        }
        return rows >= 4 && keys >= 24;
    }

    private static boolean discoverRow(int[] p, int y) {
        for (int delta = -3; delta <= 3; delta++) {
            if (near(p,420,y+delta,12) && (near(p,665,y+delta,12) || near(p,910,y+delta,12)
                    || near(p,1155,y+delta,12))) return true;
        }
        return false;
    }

    private static boolean included(int[] p, boolean expanded) {
        // The small Prime wordmark sits above the title. A large blue sports
        // logo in the title slot is not evidence that the channel is included.
        int total = 0;
        for (int y = expanded ? 518 : 96; y < (expanded ? 546 : 176); y++) {
            for (int x = 95; x < (expanded ? 115 : 156); x++) {
                int c = p[y * W + x], g = (c >>> 8) & 255, b = c & 255;
                if (red(c) < 60 && g > 72 && g < 185 && b > 165 && b > g + 58) total++;
            }
        }
        return total >= (expanded ? 25 : 74);
    }

    private static boolean sale(int[] p) {
        int lines = 0;
        for (int y = 287; y < 361; y++) {
            int pixels = 0;
            for (int x = 96; x <= 420; x++) {
                int c = p[y * W + x];
                if (red(c) > 126 && gold(c)) pixels++;
            }
            if (pixels > 24 && pixels < 240 && ++lines >= 5) return true;
        }
        return false;
    }

    private static boolean hero(int[] p) {
        // Require several aligned lines of the active white button, above the price marker.
        int lines = 0;
        for (int y = 390; y < 515; y += 3) {
            if (!dark(p[y * W + 90])) continue;
            int n = 0;
            for (int x = 106; x < 203; x += 3) if (white(p[y * W + x])) n++;
            if (n >= 25) lines++;
        }
        return lines >= 5;
    }

    private PrimeGrid() {}
}
