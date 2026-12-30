package dev.cadence.android;

import android.view.Display;
import dev.cadence.core.Rates;
import dev.cadence.core.Rates.Mode;

/** Emulator-only modes. The film selection requests the actual 60 Hz mode ID, so the system
 * reports an ignored switch. Only the test controls the mode inventory. */
public final class DisplayModes {
    public static Mode of(Display.Mode m) {
        return new Mode(m.getModeId() + 1, m.getPhysicalWidth(), m.getPhysicalHeight(), 60);
    }

    public static Mode[] list(Display display) {
        Display.Mode m = display.getMode();
        return new Mode[]{of(m), new Mode(m.getModeId(), m.getPhysicalWidth(), m.getPhysicalHeight(), Rates.FILM)};
    }

    public static Mode choose(Display d, Mode base, double fps) {
        return Rates.select(base, list(d), fps);
    }
}
