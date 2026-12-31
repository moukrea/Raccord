package dev.cadence.companion;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Targets {
    static final String[] IDS = {"com.amazon.amazonvideo.livingroom", "com.netflix.ninja", "com.disney.disneyplus"};
    static final String[] NAMES = {"Prime Video", "Netflix", "Disney+"};
    private static final Pattern PACKAGE = Pattern.compile(
            "(?<![\\w.])(com\\.amazon\\.amazonvideo\\.livingroom|com\\.netflix\\.ninja|com\\.disney\\.disneyplus)(?![\\w.])");
    private static final Pattern SURFACE = Pattern.compile("(SurfaceView\\[[^\\]]+\\])(\\(BLAST\\))?#[0-9]+");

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

    // Prime renders the live preview and a programme in the same full-size Ignite layer.
    // Surface timing is still useful there, but provides no evidence of a deliberate start.
    static boolean measurementOnly(Set<String> names) {
        for (String name : names) if (ignition(name)) return true;
        return false;
    }

    /**
     * On newer Android versions a SurfaceView may have a container and a buffer layer.
     * Count the latter once. A single animated Prime menu must stay a single surface.
     * Only pair exact titles in equal numbers. Preserve legacy and ambiguous layouts.
     */
    static void removeContainers(Set<String> names) {
        if (names.size() < 2 || names.size() > 10) return;
        Map<String, Integer> balance = new HashMap<>();
        for (String name : names) {
            Matcher row = SURFACE.matcher(name);
            if (row.matches()) balance.merge(row.group(1), row.group(2) == null ? 1 : -1, Integer::sum);
        }
        names.removeIf(name -> {
            Matcher row = SURFACE.matcher(name);
            return row.matches() && row.group(2) == null && balance.get(row.group(1)) == 0;
        });
    }

    static boolean menuOnly(Set<String> layers, boolean mediaActive) {
        return !mediaActive && layers.size() == 1 && ignition(layers.iterator().next());
    }

    static int layer(String name) {
        if (!name.contains("SurfaceView") || name.contains("Background") || name.contains("Dim Layer")
                || name.contains("Snapshot") || name.length() > 700) return -1;
        if (name.contains("com.bamtechmedia.dominguez.") &&
                !name.contains("com.bamtechmedia.dominguez.player.ui.playback.PlaybackActivity")) return -1;
        return index(name);
    }
}
