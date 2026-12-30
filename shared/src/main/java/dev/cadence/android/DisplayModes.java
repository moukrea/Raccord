package dev.cadence.android;

import android.view.Display;

import dev.cadence.core.Rates;
import dev.cadence.core.Rates.Mode;

public final class DisplayModes {
    private DisplayModes() {}

    public static Mode of(Display.Mode m) {
        return new Mode(m.getModeId(), m.getPhysicalWidth(), m.getPhysicalHeight(), m.getRefreshRate());
    }

    public static Mode[] list(Display display) {
        Display.Mode[] supported = display.getSupportedModes();
        Mode[] result = new Mode[supported.length];
        for (int i = 0; i < supported.length; i++) result[i] = of(supported[i]);
        return result;
    }

    public static Mode choose(Display display, Mode baseline, double fps) {
        return Rates.select(baseline, list(display), fps);
    }
}
