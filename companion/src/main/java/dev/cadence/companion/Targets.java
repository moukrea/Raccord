package dev.cadence.companion;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Targets {
    static final String[] IDS = {"com.amazon.amazonvideo.livingroom", "com.netflix.ninja", "com.disney.disneyplus"};
    static final String[] NAMES = {"Prime Video", "Netflix", "Disney+"};
    private static final Pattern PACKAGE = Pattern.compile(
            "(?<![\\w.])(com\\.amazon\\.amazonvideo\\.livingroom|com\\.netflix\\.ninja|com\\.disney\\.disneyplus)(?![\\w.])");

    private Targets() {}

    /**
     * SurfaceFlinger lists layers in Z order. Keep only the uppermost activity's video layers.
     * On builds without activity records require a single unambiguous video app instead.
     */
    static final class Scene {
        private int foreground = -2;
        private int single = -2;

        int accept(String layer) {
            if (layer.startsWith("ActivityRecord{")) foreground = index(layer);
            int app = layer(layer);
            if (app >= 0) {
                if (single == -2) single = app;
                if (single != app) single = -1;
            }
            return app;
        }

        int target() { return foreground == -2 ? single : foreground; }
    }

    static int index(String name) {
        // A copy may have the publisher's Java activity name after its own package prefix.
        // Its own video observer already controls that window.
        if (name.contains("dev.cadence.alt.")) return -1;
        Matcher m = PACKAGE.matcher(name);
        if (m.find()) {
            for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(m.group(1))) return i;
        }
        return -1;
    }

    // The Prime TV catalogue itself is a full-screen SurfaceView. A lone Ignite menu
    // can animate at 24/30 fps, even though no programme is playing.
    static boolean ignition(String name) {
        return layer(name) == 0 && (name.contains("/com.amazon.ignition.IgnitionActivity")
                || name.contains("/com.amazon.ignitionshared.MainActivity"));
    }

    static boolean menuOnly(java.util.Set<String> layers, boolean mediaActive) {
        return !mediaActive && layers.size() == 1 && ignition(layers.iterator().next());
    }

    static int layer(String name) {
        if (!name.contains("SurfaceView") || name.contains("Background") || name.contains("Dim Layer")
                || name.contains("Snapshot") || name.length() > 700) return -1;
        return index(name);
    }
}
