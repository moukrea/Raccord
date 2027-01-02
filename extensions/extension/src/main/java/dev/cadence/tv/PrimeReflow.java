package dev.cadence.tv;

import java.util.Arrays;
import java.util.List;

import dev.cadence.core.PrimeTabs;

import static dev.cadence.tv.PrimeGrid.W;
import static dev.cadence.tv.PrimeGrid.H;

/**
 * Compact one supported menu frame, in its original coordinates. No publisher assets,
 * text or new focus labels. Each source span moves at most once, left or up only.
 * Retain the original badge geometry separately for remote navigation.
 */
final class PrimeReflow {
    private static final int PAPER = 0xff00050d;
    private static final int NAV = 76;
    private final int[] bar = new int[W * 36];
    private final int[] rail = new int[NAV * 172];
    private final int[] shelf = new int[W * 144];

    private static int mix(int a, int b, int weight) {
        int f = 256 - weight;
        return ((((a >>> 24) * f + (b >>> 24) * weight) >>> 8) << 24)
                | (((a & 0xff00ff) * f + (b & 0xff00ff) * weight) >>> 8 & 0xff00ff)
                | (((a & 0x00ff00) * f + (b & 0x00ff00) * weight) >>> 8 & 0x00ff00);
    }

    private static int luminance(int c) {
        return (3 * (c >> 16 & 255) + 5 * (c >> 8 & 255) + (c & 255)) / 9;
    }

    private static int base(int c) {
        return (c >>> 24) > 200 && luminance(c) < 70 ? c : PAPER;
    }

    private static void move(int[] pixels, int left, int top, int right, int bottom, int dx, int dy) {
        int x = Math.max(left, -dx);
        int width = Math.min(right, W) - x;
        if (width <= 0 || dy > 0 || dx > 0) return;
        for (int y = Math.max(top, -dy); y < Math.min(bottom, H); y++) {
            System.arraycopy(pixels, y * W + x, pixels, (y + dy) * W + x + dx, width);
        }
    }

    private static void clear(int[] p, int left, int top, int right, int bottom, int color) {
        left = Math.max(0, left);
        right = Math.min(W, right);
        if (right <= left) return;
        for (int y = Math.max(top, 0); y < Math.min(H, bottom); y++) {
            Arrays.fill(p, y * W + left, y * W + right, color);
        }
    }

    // Reconstruct just the band occupied by the original glyphs. Edges feather into
    // the same column's artwork on both sides. No horizontal rule or rounded panel.
    private void navigation(int[] p, PrimeMenu m, PrimeTabs tabs, boolean collapse) {
        for (int y = 34; y < 70; y++) {
            System.arraycopy(p, y * W, bar, (y - 34) * W, W);
        }
        try {
            int end = Math.min(W, m.end);
            for (int x = NAV; x < end; x++) {
                int a = p[32 * W + x], b = p[72 * W + x];
                for (int y = 33; y < 72; y++) {
                    p[y * W + x] = mix(a,b,(y - 32) * 256 / 40);
                }
            }
            if (collapse) clear(p,NAV,0,W,84,PAPER);
            int next = 96;
            boolean text = false;
            for (int i = 0; i < PrimeTabs.COUNT; i++) {
                if (i == PrimeTabs.PRIME && text && (tabs.visible(i) || tabs.visible(PrimeTabs.SUBSCRIPTIONS)
                        || !tabs.filter && m.channelLeft != 0)) {
                    place(p, m.divider - 2, m.divider + 3, next + 1, false);
                    next += 13;
                }
                if (i == PrimeTabs.SUBSCRIPTIONS && !tabs.filter && m.channelLeft > 0) {
                    int width = m.subscriptions - 11 - m.channelLeft;
                    place(p, m.channelLeft, m.channelLeft + width, next, m.channelFocused);
                    next += width + 3;
                }
                if (!tabs.visible(i)) continue;
                int left = m.left(i) - 10;
                int right = m.right(i) + 10;
                // The selected label sometimes includes both curved sides of its
                // pill in the glyph run. Count the padding exactly once.
                if (i == m.selected && i < PrimeTabs.PRIME) {
                    int mid = (m.left(i) + m.right(i)) / 2;
                    // Sample the top of the selection, above the glyphs. The
                    // Prime logo has its own bounds and extends into the cap.
                    int lo = mid, hi = mid;
                    while (lo > NAV && highlight(bar[5*W+lo-1])) lo--;
                    while (hi < W && highlight(bar[5*W+hi])) hi++;
                    if (lo <= m.left(i)+2 && hi >= m.right(i)-2 && hi-lo < right-left+8) {
                        left = lo-1;
                        right = hi+1;
                    }
                }
                if (i == PrimeTabs.PRIME && m.storeY == 397 && m.subscriptions == 0) {
                    right = Math.max(right, m.divider + 102);
                }
                if (i < PrimeTabs.PRIME) text = true;
                place(p, left, right, next, i == m.selected);
                next += right - left + 6;
            }
        } finally {
            Arrays.fill(bar,0);
        }
    }

    private static boolean highlight(int c) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        return r > 207 && g > 207 && b > 207;
    }

    // Preserve Prime's own fonts, wordmarks, language and focus ring. When moving a
    // label, subtract the local background before placing the ink over its destination.
    private void place(int[] p, int left, int right, int dest, boolean selected) {
        left = Math.max(0, left);
        right = Math.min(Math.min(W, right), left + W - dest);
        for (int y = 34; y < 70; y++) {
            int row = y * W, saved = (y - 34) * W;
            for (int x = left; x < right; x++) {
                int color = bar[saved + x];
                int s = row + x, d = row + dest + x - left;
                int bg = mix(bar[x], bar[35 * W + x], (y - 34) * 256 / 35);
                int ink = luminance(color) - luminance(bg);
                if (selected && y >= 36 && y < 68) {
                    int cornerX = Math.min(x - left, right - 1 - x);
                    int cornerY = Math.min(y - 36, 67 - y);
                    if (cornerX >= 6 || cornerY >= 6 || ink > 17) {
                        p[d] = color;
                    }
                } else if (s == d && p[d] != PAPER) {
                    p[d] = color;
                } else if (ink > 8) {
                    p[d] = mix(p[d],color,Math.min(256, (ink - 8) * 5));
                }
            }
        }
    }

    private static void store(int[] p, PrimeMenu m) {
        if (m.expanded) {
            // The final control (Settings) follows Store and moves up by one rail slot.
            int right = 181;
            for (int x = 181; x < 298; x++) {
                if (luminance(p[456 * W + x]) < 45 && luminance(p[504 * W + x]) < 45) break;
                right = x + 1;
            }
            move(p,18,480,right,528,0,-48);
            for (int x = 18; x < right; x++) {
                int a = p[479 * W + x], b = p[529 * W + x];
                for (int y = 480; y < 529; y++) p[y * W + x] = mix(a,b,(y-479)*256/50);
            }
        } else {
            int cy = m.storeY;
            for (int x = 26; x < 69; x++) {
                int a = p[(cy - 18) * W + x], b = p[(cy + 18) * W + x];
                for (int y = cy - 17; y < cy + 18; y++) {
                    p[y * W + x] = mix(a,b,(y - cy + 18)*256/36);
                }
            }
        }
    }

    private static boolean removed(List<PrimeGrid.Box> boxes, PrimeGrid.Box row, int x) {
        for (PrimeGrid.Box b : boxes) {
            if (b.layout == row.layout && b.cardX == x && Math.abs(b.cardY - row.cardY) <= 5) return true;
        }
        return false;
    }

    private static boolean occupied(int[] p, int x, int top, int width, int height, int color) {
        int n = 0;
        for (int y = Math.max(top+9,1); y < Math.min(H,top+height-8); y += 12) {
            for (int i = x+10; i < Math.min(W,x+width-10); i += 13) {
                if (Math.abs(luminance(p[y * W + i]) - luminance(color)) > 12 && ++n >= 5) return true;
            }
        }
        return false;
    }

    // Clear the vacated tail, including a focus outline, rank and optional sports caption.
    // An incomplete last column on the screen stays incomplete. Do not invent extra titles.
    private static int row(int[] p, List<PrimeGrid.Box> boxes, PrimeGrid.Box first) {
        PrimeGrid.Layout layout = first.layout;
        int top = first.cardY, bottom = top + layout.height;
        int start = layout.columns[0] - layout.inset();
        int bg = base(p[Math.max(0, Math.min(H-1,top+24)) * W + start-9]);
        boolean caption = false;
        if (layout.sports()) {
            for (int x : layout.columns) {
                if (PrimeGrid.caption(p,x,bottom)) { caption = true; break; }
            }
        }
        int end = bottom + (caption ? 55 : 8);
        int written = 0, visible = 0;
        int tail = start - 8;
        for (int x : layout.columns) {
            if (removed(boxes,first,x)) continue;
            int dest = layout.columns[written++];
            int left = x - layout.inset() - 8;
            if (occupied(p,x,top,layout.width,layout.height,bg)) visible++;
            if (dest < x) move(p,left,top-8,x+layout.width+8,end,dest-x,0);
            tail = Math.min(W,x+layout.width+8) + dest-x;
        }
        clear(p,tail,top-8,W,end,bg);
        return visible == 0 && !layout.feature() ? end : 0;
    }

    private static void collapse(int[] p, int x, int top, int bottom) {
        int start = Math.max(top, 0);
        int shift = Math.min(H,bottom) - start;
        if (shift <= 0) return;
        move(p,x,bottom,W,H,0,-shift);
        clear(p,x,H-shift,W,H,PAPER);
    }

    private static void offers(int[] p, List<PrimeGrid.Box> boxes) {
        // Process bottom to top so removing a whole shelf does not invalidate later coordinates.
        int limit = H + 1;
        while (true) {
            PrimeGrid.Box row = null;
            for (PrimeGrid.Box b : boxes) {
                if (b.layout == null || b.cardY >= limit || row != null && b.cardY <= row.cardY) continue;
                row = b;
            }
            if (row == null) break;
            limit = row.cardY - 5;
            int end = row(p,boxes,row);
            if (row.layout.feature()) {
                boolean paired = false;
                for (PrimeGrid.Box other : boxes) {
                    if (other.layout != null && other.layout != row.layout &&
                            Math.abs(other.cardY - row.cardY) <= 5 && other.layout.feature()) {
                        paired = true;
                        if (other.layout.width > row.layout.width) row = other;
                    }
                }
                // Large and portrait cards can share a single shelf. A clipped
                // feature does not have a safe horizontal destination.
                if (paired || row.layout.width > 600) end = row.cardY + row.layout.height + 8;
            }
            if (end != 0) {
                boolean search = row.layout.search();
                int start = row.cardY - (search ? 10 : 36);
                if (!search && row.cardY == 408) start = 365;
                if (!search && Math.abs(row.cardY - 445) <= 3) start = 414;
                collapse(p,search ? 398 : NAV,start,end);
            }
        }
        for (PrimeGrid.Box b : boxes) {
            if (b.secondary) {
                int y = b.top - 2;
                for (int x = b.left - 2; x < b.right + 2; x++) {
                    int a = p[y*W + x], z = p[(b.bottom+2)*W+x];
                    for (int i = y+1; i < b.bottom+2; i++) p[i*W+x] = mix(a,z,(i-y)*256/(b.bottom+2-y));
                }
            } else if (b.detail && b.top == 0) {
                if (b.left < 100) clear(p,NAV,0,b.left,H,PAPER);
                collapse(p,b.left,0,b.bottom);
            }
        }
    }

    static boolean hero(List<PrimeGrid.Box> boxes) {
        for (PrimeGrid.Box b : boxes) if (b.detail && b.top > 0) return true;
        return false;
    }

    // When the hero is a promotion, its artwork also bleeds into the heading
    // and the unoccupied part of the shelf. Keep only the heading and real
    // cards. Use the extra room for a short first row, with the same aspect
    // ratio, order and native badges. The bottom edge fades like a scroll view.
    private void shelves(int[] p, int start, int sourceTop) {
        int card = sourceTop + 31;
        if (sourceTop != 414 || card + 152 > H) {
            collapse(p,NAV,start,sourceTop);
            return;
        }
        int[] columns = PrimeGrid.LANDSCAPE.columns;
        int count = 0;
        for (int x : columns) {
            int n = 0;
            for (int y = card+45; y < card+137; y += 6) {
                for (int j = x+10; j < Math.min(W,x+242); j += 13) {
                    if (luminance(p[y*W+j]) > 41) n++;
                }
            }
            if (n < 5) break;
            count++;
        }
        if (count < 1) {
            collapse(p,NAV,start,sourceTop);
            return;
        }
        // Do not resize a ranking, portrait poster or other unfamiliar shelf.
        boolean regular = true;
        for (int i = 0; i < count; i++) {
            int x = columns[i];
            int hits = 0;
            for (int y = card+48; y < card+136; y += 5) {
                if (luminance(p[y*W+x-7]) < 36) hits++;
            }
            if (hits < 14) regular = false;
        }
        int width = !regular ? 256 : count == 2 ? 529 : count == 1 ? 470 : count == 3 ? 348 : 256;
        int height = (width * 9 + 8) / 16;
        int top = start + 46;
        // Keep the section heading at its original size. The title is white
        // text between the final carousel dot and the top of the cards.
        int right = 96;
        for (int x = 96; x < Math.min(W, right + 26); x++) {
            for (int y = 0; y < 31; y++) {
                int c = p[(sourceTop+y)*W+x];
                if ((c & 255) > 160 && (c >> 8 & 255) > 160 && (c >> 16 & 255) > 160) {
                    right = x+2;
                    break;
                }
            }
        }
        for (int y = 0; y < 31; y++) {
            for (int x = NAV; x < W; x++) {
                int c = p[(sourceTop+y)*W+x];
                int min = Math.min(c & 255, Math.min(c >> 8 & 255,c >> 16 & 255));
                p[(start+y+6)*W+x] = x >= right || min < 72 ? PAPER : c;
            }
        }
        clear(p,NAV,start,W,start+6,PAPER);
        clear(p,NAV,start+37,W,top,PAPER);
        if (!regular) {
            collapse(p,NAV,top,card);
            fade(p,top + H - card,52);
            return;
        }
        System.arraycopy(p,card*W,shelf,0,144*W);
        try {
            int after = top+height;
            int edge = Math.min(H,after+H-card-144);
            // Copy the next row first. The first card can be taller than its
            // original, but its bottom stays above the source of the next row.
            move(p,NAV,card+144,W,H,0,after-card-144);
            clear(p,NAV,top,W,after,PAPER);
            for (int i = 0; i < count; i++) {
                int x = columns[i], dest = width == 256 ? x : 96+i*(width+22);
                if (width == 256) {
                    int len = Math.min(256,W-x);
                    for (int y = 0; y < 144; y++) System.arraycopy(shelf,y*W+x,p,(top+y)*W+dest,len);
                    continue;
                }
                for (int y = 0; y < height; y++) {
                    int sy = (143*256*y)/(height-1);
                    int src = (sy/256)*W+x;
                    int src2 = sy/256 == 143 ? src : src+W;
                    int row = (top+y)*W+dest;
                    int curve = 13 - Math.min(y,height-1-y);
                    int inset = curve > 0 ? 13 - (int)Math.sqrt(169-curve*curve) : 0;
                    for (int j = inset; j < width-inset && dest+j < W; j++) {
                        int sx = (255*256*j)/(width-1), offset = sx/256;
                        int k = Math.min(255,offset+1);
                        int a = mix(shelf[src+offset],shelf[src+k],sx&255);
                        int b = mix(shelf[src2+offset],shelf[src2+k],sx&255);
                        p[row+j] = mix(a,b,sy&255);
                    }
                }
            }
            fade(p,edge,52);
        } finally {
            Arrays.fill(shelf,0);
        }
    }

    private static void fade(int[] p, int edge, int depth) {
        for (int y = Math.max(0,edge-depth); y < edge; y++) {
            for (int x = NAV; x < W; x++) {
                int pos = y*W+x;
                p[pos] = mix(PAPER,p[pos],(edge-y-1)*256/depth);
            }
        }
        clear(p,NAV,edge,W,H,PAPER);
    }

    // This buffer belongs to a single background worker and is cleared by its caller.
    // Moving the shelf all the way up replaces a featured offer, including its backdrop.
    void compose(int[] p, PrimeMenu menu, List<PrimeGrid.Box> boxes, PrimeTabs tabs) {
        if (p == null || p.length != W * H || !tabs.enabled()) return;
        boolean collapse = tabs.filter && hero(boxes);
        if (tabs.filter) {
            if (!boxes.isEmpty()) offers(p,boxes);
            if (menu.rail) store(p,menu);
        }
        if (menu.top()) navigation(p,menu,tabs,collapse);
        if (collapse) {
            int bottom = 0;
            for (PrimeGrid.Box b : boxes) if (b.detail && b.top > 0) bottom = Math.max(bottom,b.bottom);
            int start = menu.top() ? 94 : 22;
            if (menu.rail) {
                for (int i = 0; i < 172; i++) {
                    System.arraycopy(p,(i+294)*W,rail,i*NAV,NAV);
                }
            }
            try {
                clear(p,0,0,NAV,H,PAPER);
                clear(p,NAV,menu.top() ? 84 : 0,W,start,PAPER);
                shelves(p,start,bottom);
                if (menu.rail) {
                    for (int i = 0; i < 172; i++) {
                        for (int x = 25; x < 69; x++) {
                            int c = rail[i*NAV+x];
                            if (luminance(c) >= 55) p[(i+294)*W+x] = c;
                        }
                    }
                }
            } finally {
                Arrays.fill(rail,0);
            }
        }
    }
}
