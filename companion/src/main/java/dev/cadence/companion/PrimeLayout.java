package dev.cadence.companion;

import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Prime's Ignite UI and decoder can both animate. Keep only names in the current pair. */
final class PrimeLayout {
    private static final Pattern GEOMETRY = Pattern.compile(
            "z=\\s*(-?\\d{1,5}),\\s*pos=\\(\\s*(-?\\d{1,5}),\\s*(-?\\d{1,5})\\),\\s*"
                    + "size=\\(\\s*(\\d{1,5}),\\s*(\\d{1,5})\\)");
    private static final long SECOND = 1_000_000_000L;
    private String menu;
    private String first, second, current;
    private Rect a, b;
    private long next;
    private boolean preview;

    boolean select(Set<String> names, boolean mediaActive) {
        if (menu != null && !names.contains(menu)) menu = null;
        if (Targets.menuOnly(names, mediaActive)) {
            menu = names.iterator().next();
            names.clear();
        }
        if (first == null || names.size() != 2 || !names.contains(first) || !names.contains(second)) {
            first = second = current = null;
            next = 0;
            preview = false;
            if (names.size() == 2) {
                java.util.Iterator<String> it = names.iterator();
                String x = it.next(), y = it.next();
                if (Targets.ignition(x) && Targets.ignition(y)) {
                    first = x;
                    second = y;
                }
            }
        }
        // Never choose a previously observed menu when the separate decoder is present.
        if (first != null && menu != null) names.remove(menu);
        return first != null;
    }

    boolean begin(long nowNs) {
        if (first == null || nowNs < next) return false;
        current = null;
        a = b = null;
        return true;
    }

    // Android 11's text dump pairs the exact layer name with the following geometry.
    // Reject look-alikes, support layers and buffer dimensions without a window position.
    void accept(String line) {
        if (first == null) return;
        if (line.startsWith("+ ")) {
            current = null;
            if (!line.startsWith("+ BufferQueueLayer (") && !line.startsWith("+ BufferStateLayer (")) return;
            if (line.endsWith("(" + first + ")")) current = first;
            if (line.endsWith("(" + second + ")")) current = second;
            return;
        }
        if (current == null || !line.contains("layerStack=")) return;
        String layer = current;
        current = null;
        Matcher m = GEOMETRY.matcher(line);
        if (!m.find()) return;
        Rect rect = new Rect(m);
        if (layer.equals(first)) a = rect;
        else b = rect;
    }

    void finish(long nowNs, boolean complete) {
        preview = false;
        if (complete && a != null && b != null) {
            if (a.inside(b) && (menu == null || menu.equals(second))) {
                menu = second;
                preview = true;
            } else if (b.inside(a) && (menu == null || menu.equals(first))) {
                menu = first;
                preview = true;
            }
        }
        // Sparse optional check, only after a cadence was found in the known pair.
        next = nowNs + (!complete || a == null || b == null ? 60 : preview ? 2 : 5) * SECOND;
        current = null;
        a = b = null;
    }

    boolean preview() { return preview; }

    private static final class Rect {
        final int z, x, y, w, h;
        Rect(Matcher m) {
            z = Integer.parseInt(m.group(1));
            x = Integer.parseInt(m.group(2));
            y = Integer.parseInt(m.group(3));
            w = Integer.parseInt(m.group(4));
            h = Integer.parseInt(m.group(5));
        }
        boolean inside(Rect screen) {
            return screen.x == 0 && screen.y == 0 && screen.w >= 640 && screen.h >= 360
                    && z < screen.z && w > 0 && h > 0 && x >= 0 && y >= 0 && (x > 0 || y > 0)
                    && w <= screen.w * .85 && h <= screen.h * .85
                    && x + w <= screen.w + 2 && y + h <= screen.h + 2;
        }
    }
}
