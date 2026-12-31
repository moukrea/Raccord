package dev.cadence.tv;

import static dev.cadence.tv.PrimeGrid.W;
import static dev.cadence.tv.PrimeGrid.H;

/**
 * Positive recognition of a single, focused play button on a Prime details page.
 * Only scalar comparisons survive the menu scan. No title text, menu images or account lookups.
 */
final class PrimeAction {
    private final int x, y, width, height, badge;
    private final long button, details, inclusion;

    private PrimeAction(int[] pixels, int x, int y, int width, int height, int badge) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.badge = badge;
        // Exact masks of light glyphs. Do not compare the artwork or the progress bar.
        button = signature(pixels, x, y, width, height, true);
        details = signature(pixels, x, 70, 422, y - 93, false);
        inclusion = signature(pixels, x, badge - 10, 222, 21, false);
    }

    boolean same(PrimeAction other) {
        return other != null && x == other.x && y == other.y && width == other.width
                && height == other.height && badge == other.badge && button == other.button
                && details == other.details && inclusion == other.inclusion;
    }

    private static long signature(int[] p, int x, int y, int w, int h, boolean dark) {
        long value = 0xcbf29ce484222325L;
        int hits = 0;
        for (int j = y; j < y + h; j++) {
            for (int i = x; i < x + w; i++) {
                int k = j * W + i;
                if (dark ? ink(p[k]) : light(p[k])) {
                    value = (value ^ k) * 0x100000001b3L;
                    hits++;
                }
            }
        }
        return hits < 180 ? 0 : value;
    }

    private static boolean light(int c) {
        return c >>> 24 > 174 && (c >>> 16 & 255) > 168 && (c >>> 8 & 255) > 168 && (c & 255) > 168;
    }

    private static boolean ink(int c) {
        return c >>> 24 > 174 && (c >>> 16 & 255) < 93 && (c >>> 8 & 255) < 93 && (c & 255) < 103;
    }

    private static boolean blue(int c) {
        int r = c >>> 16 & 255, g = c >>> 8 & 255, b = c & 255;
        return c >>> 24 > 174 && r < 66 && g > 65 && g < 185 && b > 152 && b > g + 50;
    }

    /** Reject golden text and shopping bag icons anywhere among the main actions. */
    private static boolean offer(int[] p, int x, int y, int end) {
        int count = 0;
        for (int j = y; j < end; j++) {
            for (int i = x; i < 575; i++) {
                int c = p[j * W + i], r = c >>> 16 & 255, g = c >>> 8 & 255, b = c & 255;
                if (r > 169 && g >= 120 && g <= r && b * 2 < g && ++count > 9) return true;
            }
        }
        return false;
    }

    // The first dark shape on the focused white control must be a right-facing triangle.
    private static boolean triangle(int[] p, int x, int cy) {
        int left = x + 7;
        while (left < x + 40 && !ink(p[cy * W + left])) left++;
        if (left < x + 12 || left > x + 33) return false;
        int top = cy, bottom = cy;
        while (top > cy - 14 && ink(p[(top - 1) * W + left + 1])) top--;
        while (bottom < cy + 14 && ink(p[(bottom + 1) * W + left + 1])) bottom++;
        if (bottom - top < 9 || bottom - top > 22 || Math.abs(top + bottom - 2 * cy) > 4) return false;
        int centre = (top + bottom) / 2;
        int widest = 0, area = 0, good = 0;
        for (int j = top; j <= bottom; j++) {
            int row = W * j + left;
            if (ink(p[row - 2]) || !ink(p[row + 1])) return false;
            int edge = 2;
            while (edge <= 22 && ink(p[row + edge])) edge++;
            if (edge > 22 || ink(p[row + edge + 1]) || ink(p[row + edge + 2])) return false;
            if (Math.abs(j - centre) <= 1) widest = Math.max(widest, edge);
            area += edge;
            double radius = (bottom - top) / 2.0;
            double expected = 1.65 * (radius - Math.abs(j - (top + bottom) * .5)) + 2;
            if (Math.abs(edge - expected) < 3.5) good++;
        }
        int full = (bottom - top + 1) * widest;
        return widest >= 9 && widest <= 20 && good >= bottom - top - 1
                && area * 10 >= full * 4 && area * 10 <= full * 7;
    }

    // Blue disc with the two connected strokes of a dark tick. A blue dot alone is ambiguous.
    private static boolean check(int[] p, int x, int cy) {
        int area = 0, shadow = 0;
        for (int j = -7; j <= 7; j++) {
            for (int i = -7; i <= 7; i++) {
                int c = p[(cy + j) * W + x + i];
                if (blue(c)) {
                    area++;
                    if (Math.abs(i) + Math.abs(j) >= 12) return false;
                } else if (Math.abs(i) <= 4 && Math.abs(j) <= 3 && (c & 255) < 138) shadow++;
            }
        }
        if (area < 83 || area > 164 || shadow < 7 || shadow > 38) return false;
        int best = 0;
        for (int h = -1; h <= 1; h++) {
            int score = 0;
            for (int i = -3; i <= 3; i++) {
                int j = (i <= -1 ? i + 3 : 1 - i) + h;
                int at = (cy + j) * W + x + i;
                if (!blue(p[at]) && (p[at] & 255) < 160) score++;
                if (blue(p[at + (j > 0 ? -3 : 3) * W])) score++;
            }
            best = Math.max(best, score);
        }
        return best >= 11;
    }

    private static boolean badgeRow(int[] p, int x, int y) {
        int n = 0;
        for (int i = x + 1; i < x + 15; i++) {
            if (blue(p[y * W + i]) && ++n >= 3) return true;
        }
        return false;
    }

    static PrimeAction scan(int[] p, PrimeLabel label) {
        if (p == null || p.length != W * H || label == null) return null;
        int start = -1, end = -1;
        // The text and play triangle leave the first 10 pixels inside the white button blank.
        for (int j = 268; j < 541; j++) {
            if (!light(p[j * W + 105]) || !light(p[j * W + 107])) continue;
            int row = j;
            while (j < 540 && light(p[(j + 1) * W + 105]) && light(p[(j + 1) * W + 107])) j++;
            if (j - row < 38) continue;
            if (start >= 0 || j - row > 83) return null;
            start = row;
            end = j;
        }
        if (start < 0) return null;
        int cy = (start + end) / 2;
        int x = 105;
        while (x >= 86 && light(p[cy * W + x - 1])) x--;
        if (x < 92 || x > 100 || !triangle(p, x, cy)) return null;
        int right = x + 12;
        while (right < 520 && light(p[(start + 4) * W + right])
                && light(p[(end - 4) * W + right])) right++;
        if (right < x + 112 || right > x + 380 || !light(p[cy * W + right - 6])) return null;
        if (light(p[(start - 4) * W + x + 10]) || light(p[(end + 4) * W + x + 10])) return null;
        // Require two lines of nearby metadata or synopsis above the control.
        int lines = 0, blank = 3;
        for (int j = 96; j < start - 8; j++) {
            int n = 0;
            for (int i = x; i < x + 375; i++) if (light(p[j * W + i])) n++;
            if (n > 18 && n < 300) {
                if (blank >= 3) lines++;
                blank = 0;
            } else blank++;
        }
        if (lines < 2) return null;
        int badge = -1;
        for (int j = end + 9; j <= end + 46; j++) {
            if (!badgeRow(p, x, j)) continue;
            int top = j;
            while (j < end + 53 && badgeRow(p, x, j + 1)) j++;
            if (j - top < 9 || j - top > 18) continue;
            int centre = (j + top) / 2;
            if (badge >= 0 || !check(p, x + 8, centre)) return null;
            badge = centre;
        }
        if (badge < 0 || offer(p, x - 2, start - 8, badge + 22)
                || !label.included(p, x + 17, badge)) return null;
        PrimeAction result = new PrimeAction(p, x, start, right - x, end - start + 1, badge);
        return result.button != 0 && result.inclusion != 0 && result.details != 0 ? result : null;
    }
}
