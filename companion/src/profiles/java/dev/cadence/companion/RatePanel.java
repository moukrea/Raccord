package dev.cadence.companion;

import android.accessibilityservice.AccessibilityService;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.function.DoubleConsumer;

/**
 * Focusable only while the user-requested picker is on screen. Key events are ordinary view
 * events from this panel. The accessibility service has no keyboard filtering capability.
 */
final class RatePanel {
    private final WindowManager wm;
    private final LinearLayout window;
    private final TextView selection, hint;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<ProfileRules.Choice> choices;
    private final DoubleConsumer result;
    private final Runnable countdown = this::refresh;
    private boolean attached;
    private long deadline;
    private int index;

    RatePanel(AccessibilityService service, int app, List<ProfileRules.Choice> choices, DoubleConsumer result) {
        this.choices = choices;
        this.result = result;
        wm = service.getSystemService(WindowManager.class);
        window = new LinearLayout(service);
        window.setOrientation(LinearLayout.VERTICAL);
        window.setGravity(Gravity.CENTER_HORIZONTAL);
        window.setFocusable(true);
        window.setFocusableInTouchMode(true);
        window.setPadding(dp(18), dp(12), dp(18), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xfa101f32);
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), 0x8066e8ce);
        window.setBackground(bg);
        add("Cadence TV    ·    " + Targets.NAMES[app], 15, 0xffc7d7ea, 23);
        selection = add("", 22, 0xff66e8ce, 38);
        hint = add("", 13, 0xffc7d7ea, 22);
        window.setOnKeyListener((v, key, event) -> onKey(key, event));
        window.setOnClickListener(v -> choose());
    }

    private int dp(int value) {
        return Math.round(window.getResources().getDisplayMetrics().density * value);
    }

    private TextView add(String value, int size, int color, int height) {
        TextView t = new TextView(window.getContext());
        t.setGravity(Gravity.CENTER);
        t.setText(value);
        t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        window.addView(t, LinearLayout.LayoutParams.MATCH_PARENT, dp(height));
        return t;
    }

    void show() {
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                dp(478), WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        params.y = dp(26);
        params.setTitle("Cadence TV · Choix de fréquence");
        deadline = SystemClock.uptimeMillis() + 12000;
        attached = true;
        refresh();
        wm.addView(window, params);
        window.requestFocus();
    }

    private void refresh() {
        ui.removeCallbacks(countdown);
        if (!attached) return;
        long seconds = (deadline - SystemClock.uptimeMillis() + 999) / 1000;
        if (seconds <= 0) {
            result.accept(0);
            return;
        }
        String text = index == 0 ? "Garder la fréquence actuelle" : choices.get(index - 1).description();
        selection.setText("‹    " + text + "    ›");
        hint.setText("Gauche / droite    ·    OK pour valider    ·    Retour pour annuler    ·    " + seconds + " s");
        window.setContentDescription(text + ". Gauche ou droite pour choisir. OK pour valider.");
        ui.postDelayed(countdown, 500);
    }

    private boolean onKey(int key, KeyEvent event) {
        if (!attached) return false;
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean up = event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled();
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (down && event.getRepeatCount() == 0) {
                    int count = choices.size() + 1;
                    index = (index + (key == KeyEvent.KEYCODE_DPAD_LEFT ? count - 1 : 1)) % count;
                    deadline = SystemClock.uptimeMillis() + 12000;
                    refresh();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (up) choose();
                return true;
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_ESCAPE:
                if (up) result.accept(0);
                return true;
            default:
                return false;
        }
    }

    private void choose() {
        if (attached) result.accept(index == 0 ? 0 : choices.get(index - 1).fps);
    }

    void dismiss() {
        ui.removeCallbacks(countdown);
        if (!attached) return;
        attached = false;
        try {
            // Defer final removal when this is called inside ViewRootImpl's key dispatch.
            wm.removeView(window);
        } catch (IllegalArgumentException ignored) {
            // Android may have removed the window with the service token.
        }
    }
}
