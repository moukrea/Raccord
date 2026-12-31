package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Build;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;

import java.util.function.Supplier;

import dev.cadence.android.DisplayModes;
import dev.cadence.core.Rates;
import dev.cadence.core.Rates.Mode;

/** A single non-interactive window. Removing it releases the preference, including on process death. */
final class ModeOverlay {
    private final WindowManager wm;
    private final Context context;
    private final int type;
    private View view;
    private Mode baseline;

    ModeOverlay(Context context) {
        this(context, LayoutParams.TYPE_APPLICATION_OVERLAY);
    }

    ModeOverlay(Context context, int type) {
        this.context = context;
        this.type = type;
        wm = context.getSystemService(WindowManager.class);
    }

    Mode actual() { return DisplayModes.of(wm.getDefaultDisplay().getMode()); }
    boolean owns() { return view != null; }

    /** Apply the preference now. Format the outcome in the dashboard's current language. */
    Supplier<String> request(double fps, boolean automatic) {
        return request(fps, automatic, false);
    }

    Supplier<String> request(double fps, boolean automatic, boolean seamlessOnly) {
        Display d = wm.getDefaultDisplay();
        Mode now = actual();
        if (baseline == null) baseline = now;
        Mode best = DisplayModes.choose(d, baseline, fps);
        if (now.width != baseline.width || now.height != baseline.height) {
            clear();
            return () -> tr("Resolution changed, request withdrawn");
        }
        if (best == null) {
            clear();
            return () -> tr("No matching mode at this resolution");
        }
        if (best.id == baseline.id) {
            clear();
            return () -> tr("Original mode already matches");
        }
        if (Rates.matches(now.hz, fps)) return () -> tr("Display already matches the video");
        if (!automatic) return () -> tr("Target ") + RateText.hz(best.hz) + tr(" Hz · observing");
        if (seamlessOnly && !seamless(d, best.hz)) {
            return () -> tr("HDMI switch during playback avoided. Use the copy to prepare the display.");
        }
        LayoutParams p = new LayoutParams(1, 1, type,
                LayoutParams.FLAG_NOT_FOCUSABLE | LayoutParams.FLAG_NOT_TOUCHABLE
                        | LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START;
        p.setTitle("Raccord");
        p.preferredDisplayModeId = best.id;
        if (view == null) {
            View v = new View(context);
            v.setBackgroundColor(0x01000000);
            wm.addView(v, p);
            view = v;
        } else wm.updateViewLayout(view, p);
        return () -> tr("Requested ") + RateText.hz(best.hz) + " Hz";
    }

    private static boolean seamless(Display d, double hz) {
        if (Build.VERSION.SDK_INT >= 31) {
            for (float rate : d.getMode().getAlternativeRefreshRates()) {
                if (Math.abs(rate - hz) < .003) return true;
            }
        }
        return false;
    }

    void clear() {
        try {
            if (view != null) wm.removeViewImmediate(view);
        } catch (IllegalArgumentException ignored) {
            // The window was already removed by Android.
        } finally {
            view = null;
            baseline = null;
        }
    }
}
