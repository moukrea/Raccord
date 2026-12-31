package dev.cadence.companion;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import dev.cadence.core.Rates;

/** Simulated inventory, actual TYPE_APPLICATION_OVERLAY window added and removed on the AVD. */
public final class OverlayLab extends Activity {
    private static final String TAG = "CadenceOverlayLab";
    private ModeOverlay overlay;
    private boolean running;
    private boolean visiting;
    private boolean returned;
    private static View window;

    // Test the production one-pixel window itself, including attachment during a real
    // Activity transition. A single-mode AVD cannot exercise an actual HDMI resync.
    private static void verifyWindow(Activity host) {
        if (window == null || !window.isAttachedToWindow() || !window.isShown()
                || !host.hasWindowFocus() || window.hasWindowFocus()) {
            throw new AssertionError("Overlay detached or focus lost");
        }
        WindowManager.LayoutParams p = (WindowManager.LayoutParams) window.getLayoutParams();
        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        if (p.type != WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                || (p.flags & flags) != flags || p.width != 1 || p.height != 1
                || p.preferredDisplayModeId != host.getWindowManager().getDefaultDisplay().getMode().getModeId()) {
            throw new AssertionError("Overlay parameters changed");
        }
    }

    public static final class Player extends Activity {
        private boolean checking;

        @Override public void onWindowFocusChanged(boolean focused) {
            super.onWindowFocusChanged(focused);
            if (!focused || checking) return;
            checking = true;
            getWindow().getDecorView().postDelayed(() -> {
                verifyWindow(this);
                Log.i(TAG, "Overlay attached in the focused player");
                setResult(RESULT_OK);
                finish();
            }, 900);
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != 1 || result != RESULT_OK || !visiting) throw new AssertionError("Interrupted");
        returned = true;
    }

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
            if (running && !visiting) throw new AssertionError("Overlay took focus");
            return;
        }
        if (returned) {
            returned = false;
            getWindow().getDecorView().postDelayed(() -> {
                verifyWindow(this);
                running = visiting = false;
                overlay.clear();
                if (overlay.owns() || window.isAttachedToWindow()) throw new AssertionError("Removal failed");
                Log.i(TAG, "PASS");
                finish();
            }, 700);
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
        try {
            java.lang.reflect.Field field = ModeOverlay.class.getDeclaredField("view");
            field.setAccessible(true);
            window = (View) field.get(overlay);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            verifyWindow(this);
            visiting = true;
            startActivityForResult(new Intent(this, Player.class), 1);
        }, 900);
    }

    @Override public void onDestroy() {
        if (overlay != null) overlay.clear();
        window = null;
        super.onDestroy();
    }
}
