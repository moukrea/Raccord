package dev.cadence.android;

import android.view.Display;

import dev.cadence.core.Rates;
import dev.cadence.core.Rates.Mode;

/**
 * Test-only inventory for an AVD that has exactly one real mode.
 * Give the simulated film mode the real ID, so Android never receives an invalid request.
 * The reported screen rate stays at 60 to exercise the ignored-request branch.
 */
public final class DisplayModes {
    public static Mode of(Display.Mode m) {
        return new Mode(m.getModeId() + 1, m.getPhysicalWidth(), m.getPhysicalHeight(), 60);
    }

    public static Mode[] list(Display display) {
        return new Mode[]{of(display.getMode())};
    }

    public static Mode choose(Display d, Mode baseline, double fps) {
        Mode film = new Mode(d.getMode().getModeId(), baseline.width, baseline.height, Rates.FILM);
        return Rates.select(baseline, new Mode[]{baseline, film}, fps);
    }
}
