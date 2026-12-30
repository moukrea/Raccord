package dev.cadence.companion;

import dev.cadence.core.Rates;
import dev.cadence.core.Rates.Mode;
import java.util.ArrayList;
import java.util.List;

/** User choices are never interpreted as measurements from a decoder. */
final class ProfileRules {
    static final double ASK = -1;
    static final double OFF = 0;
    private static final double[] RATES = {
        Rates.FILM, 24, 25, Rates.NTSC, 30, 2 * Rates.FILM, 48, 50, 2 * Rates.NTSC, 60,
        100, 4 * Rates.NTSC, 120
    };

    private ProfileRules() {}

    static int app(CharSequence name) {
        if (name != null) {
            for (int i = 0; i < Targets.IDS.length; i++) {
                if (Targets.IDS[i].contentEquals(name)) return i;
            }
        }
        return -1;
    }

    static int foreground(CharSequence name, String ownPackage, int active) {
        // A delayed event from the chooser can arrive after its window is gone. Opening
        // the dashboard is handled explicitly by ProfilesActivity.onResume().
        return name != null && ownPackage.contentEquals(name) ? active : app(name);
    }

    static double parse(String pref) {
        if ("ask".equals(pref)) return ASK;
        if (pref == null) return OFF;
        try {
            return Rates.canonical(Double.parseDouble(pref));
        } catch (NumberFormatException ignored) {
            return OFF;
        }
    }

    static String encode(double choice) {
        return choice == ASK ? "ask" : Double.toString(Rates.canonical(choice));
    }

    static String label(double choice) {
        if (choice == OFF) return "Désactivé";
        if (choice == ASK) return "Demander";
        return RateText.hz(choice) + " i/s";
    }

    static final class Choice {
        final double fps;
        final Mode target;
        Choice(double fps, Mode target) { this.fps = fps; this.target = target; }
        String description() {
            return label(fps) + "    →    " + RateText.hz(target.hz) + " Hz";
        }
    }

    static List<Choice> supported(Mode baseline, Mode[] modes, boolean changesOnly) {
        List<Choice> choices = new ArrayList<>();
        for (double fps : RATES) {
            Mode target = Rates.select(baseline, modes, fps);
            if (target != null && (!changesOnly || target.id != baseline.id)) {
                choices.add(new Choice(fps, target));
            }
        }
        return choices;
    }

    /** A single trigger per session. A cancelled panel stays closed until a genuine restart. */
    static final class Gate {
        static final int NONE = 0, START = 1, STOP = 2;
        static final long AUDIO_DELAY = 3200, OPEN_DELAY = 1000, SILENCE_DELAY = 15000;
        private boolean triggered;
        private long since = -1;

        void reset() { since = -1; triggered = false; }

        int tick(long now, boolean audioTrigger, boolean audioActive) {
            boolean present = !audioTrigger || audioActive;
            if (present == triggered) {
                since = -1;
                return NONE;
            }
            if (since < 0 || since > now) since = now;
            long delay = !present ? SILENCE_DELAY : (audioTrigger ? AUDIO_DELAY : OPEN_DELAY);
            if (now - since < delay) return NONE;
            triggered = present;
            since = -1;
            return triggered ? START : STOP;
        }
    }
}
