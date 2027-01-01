package dev.cadence.tv;

import static dev.cadence.tv.PrimeGrid.W;
import static dev.cadence.tv.PrimeGrid.H;

/**
 * Positive recognition of a single, focused play button on a Prime details page.
 * Only short-lived stroke summaries survive the scan. No title strings or account lookups.
 */
final class PrimeAction {
    private final int x, y, width, height, badge;
    private final Strokes button, details, inclusion;

    private PrimeAction(int[] pixels, int x, int y, int width, int height, int badge) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.badge = badge;
        // Do not compare the artwork or the progress bar.
        boolean episode = y > 500;
        // Keep the sample grid fixed when a rounded corner or a badge edge
        // moves by one pixel. Compare the detected bounds separately.
        button = episode ? new Strokes(pixels, 106, 530, 270, 29, true)
                : new Strokes(pixels, x + 6, y + 3, width - 12, height - 6, true);
        // Recent episode pages place the episode number and title alongside the controls.
        // The trailer and the changing playback position are outside these comparisons.
        details = episode ? new Strokes(pixels, 416, 570, 475, 62, false)
                : new Strokes(pixels, x, 70, 422, y - 93, false);
        inclusion = episode ? new Strokes(pixels, 115, 635, 211, 21, false)
                : new Strokes(pixels, x + 17, badge - 10, 211, 21, false);
    }

    boolean same(PrimeAction other) {
        if (other == null) return false;
        int tolerance = y > 500 ? 1 : 0;
        if (Math.abs(x - other.x) > tolerance || Math.abs(y - other.y) > tolerance
                || Math.abs(width - other.width) > tolerance || Math.abs(height - other.height) > tolerance
                || Math.abs(badge - other.badge) > tolerance) return false;
        return button.same(other.button) && details.same(other.details) && inclusion.same(other.inclusion);
    }

    // At 4K the menu is sampled at a slightly different subpixel phase on return.
    // Compare local ink coverage, with an absolute per-cell limit so changing a
    // single episode digit cannot be diluted by an otherwise identical synopsis.
    private static final class Strokes {
        private final long[] cells;
        private final int total;
        private final boolean present;

        Strokes(int[] p, int x, int y, int w, int h, boolean dark) {
            int columns = (w + 3) / 4;
            cells = new long[columns * ((h + 3) / 4)];
            int hits = 0, sum = 0;
            for (int j = 0; j < h; j++) {
                int row = (y + j) * W + x;
                int base = (j / 4) * columns;
                for (int i = 0; i < w; i++) {
                    int c = p[row + i];
                    if (c >>> 24 <= 174) continue;
                    if (dark ? ink(c) : light(c)) hits++;
                    int r = c >>> 16 & 255, g = c >>> 8 & 255, b = c & 255;
                    int v = dark ? 255 - Math.max(r, Math.max(g, b)) : Math.min(r, Math.min(g, b));
                    int amount = Math.min(16, Math.max(0, (v - 56) / 9));
                    int at = base + i / 4;
                    // Track only strong strokes and definite gaps. A softened edge
                    // belongs to neither, so resampling it cannot flip an exact bit.
                    int bit = 4 * (j & 3) + (i & 3);
                    if (v >= 196) cells[at] |= 1L << (bit + 16);
                    else if (v <= 66) cells[at] |= 1L << (bit + 32);
                    cells[at] += amount;
                    sum += amount;
                }
            }
            total = sum;
            present = hits >= 180;
        }

        boolean same(Strokes other) {
            if (!present || !other.present || cells.length != other.cells.length) return false;
            int error = 0;
            for (int i = 0; i < cells.length; i++) {
                long a = cells[i], b = other.cells[i];
                // Reject even one definite foreground-to-background change.
                if ((((a >>> 16) & b | (b >>> 16) & a) & 0xffff0000L) != 0) return false;
                int diff = Math.abs((int) (a & 511) - (int) (b & 511));
                // Allow up to 2.5 pixels of fractional coverage per 4 x 4 cell.
                if (diff > 40) return false;
                error += diff;
            }
            return error * 100L <= 16L * Math.min(total, other.total);
        }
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
    private static boolean triangle(int[] p, int x, int cy, boolean centred) {
        int left = x + 7;
        int limit = x + (centred ? 96 : 33);
        while (left <= limit && !ink(p[cy * W + left])) left++;
        if (left < x + 12 || left > limit) return false;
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
        if (light(p[544 * W + 105]) && light(p[544 * W + 375])) return episode(p, label);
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
        if (x < 92 || x > 100 || !triangle(p, x, cy, false)) return null;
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
        return result.button.present && result.inclusion.present && result.details.present ? result : null;
    }

    // Episode layout with an unfocused upsell below Resume. Never treat the second
    // control, the progress bar or the moving trailer as a candidate.
    private static PrimeAction episode(int[] p, PrimeLabel label) {
        int start = 544, end = 544;
        while (start > 518 && light(p[(start - 1) * W + 105])) start--;
        while (end < 570 && light(p[(end + 1) * W + 105])) end++;
        if (start < 523 || start > 529 || end < 560 || end > 565) return null;
        int cy = (start + end) / 2;
        int x = 105, right = 375;
        while (x > 92 && light(p[cy * W + x - 1])) x--;
        while (right < 392 && light(p[cy * W + right])) right++;
        if (x < 95 || x > 101 || right < 381 || right > 387 || !triangle(p, x, cy, true)) return null;
        for (int i = x + 10; i < right - 10; i += 4) {
            if (!light(p[(start + 4) * W + i]) || !light(p[(end - 4) * W + i])
                    || light(p[590 * W + i]) || light(p[617 * W + i])) return null;
        }
        int badge = -1;
        for (int j = 634; j <= 657; j++) {
            if (!badgeRow(p, x, j)) continue;
            int top = j;
            while (j < 659 && badgeRow(p, x, j + 1)) j++;
            if (j - top < 9 || j - top > 18 || badge >= 0) return null;
            badge = (top + j) / 2;
        }
        if (badge < 642 || badge > 648 || !check(p, x + 8, badge)
                || offer(p, x - 2, start - 8, badge + 22)
                || !label.included(p, x + 17, badge)) return null;
        PrimeAction result = new PrimeAction(p, x, start, right - x, end - start + 1, badge);
        return result.button.present && result.inclusion.present && result.details.present ? result : null;
    }
}
