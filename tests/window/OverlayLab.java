package dev.cadence.companion;

import android.app.Activity;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.WindowManager;
import dev.cadence.core.Rates;

/** Simulated inventory, actual TYPE_APPLICATION_OVERLAY window added and removed on the AVD. */
public final class OverlayLab extends Activity {
    private static final String TAG = "CadenceOverlayLab";
    private ModeOverlay overlay;
    private boolean running;
    private boolean lostFocus;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Settings.canDrawOverlays(this)) throw new AssertionError("AVD missing test permission");
        Context context = this;
        if (Build.VERSION.SDK_INT >= 30) {
            context = createDisplayContext(getWindowManager().getDefaultDisplay()).createWindowContext(
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        }
        overlay = new ModeOverlay(context);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) {
            if (running) lostFocus = true;
            return;
        }
        if (running || overlay == null) return;
        running = true;
        Log.i(TAG, "Activity has input focus before adding overlay");
        Log.i(TAG, overlay.request(Rates.FILM, false).get());
        if (overlay.owns()) throw new AssertionError("Observation created a window");
        Log.i(TAG, overlay.request(25, true).get());
        if (overlay.owns()) throw new AssertionError("Requested unsupported refresh rate");
        Log.i(TAG, overlay.request(Rates.FILM, true).get());
        if (!overlay.owns()) throw new AssertionError("Window missing");
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (!hasWindowFocus() || lostFocus) throw new AssertionError("Activity lost focus during overlay");
            running = false;
            overlay.clear();
            if (overlay.owns()) throw new AssertionError("Removal failed");
            Log.i(TAG, "PASS");
            finish();
        }, 3300);
    }

    @Override public void onDestroy() {
        if (overlay != null) overlay.clear();
        super.onDestroy();
    }
}
