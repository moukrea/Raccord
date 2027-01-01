package dev.cadence.tv;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Window;
import android.widget.TextView;

/** Briefly put the video Activity in the background for a non-seamless HDMI hand-off. */
public final class PrepareScreen extends Activity {
    private boolean done;

    @Override public void onCreate(Bundle state) {
        setTheme(android.R.style.Theme_Material_NoActionBar_Fullscreen);
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        TextView message = new TextView(this);
        message.setGravity(Gravity.CENTER);
        message.setBackgroundColor(Color.BLACK);
        message.setTextColor(0xff9dccc6);
        message.setTextSize(19);
        java.util.Locale locale = java.util.Locale.getDefault();
        String note = "fr".equals(locale.getLanguage())
                ? "Préparation de l’écran…\nVérifie la fiche avant de relancer la lecture."
                : "Preparing the display…\nCheck the title before choosing Play again.";
        if (getIntent().getBooleanExtra("resume", false)) {
            note = "fr".equals(locale.getLanguage())
                    ? "Reprise si la fiche reste identique.\nAppuie sur une flèche pour annuler."
                    : "Resuming if the details still match.\nPress an arrow to cancel.";
        }
        message.setText("Raccord    ·    " + String.format(locale, "%.3f Hz", getIntent().getDoubleExtra("hz", 0))
                + "\n\n" + note);
        setContentView(message);
        if (state != null || getIntent().getDoubleExtra("hz", 0) <= 0) {
            end(false);
            return;
        }
        // A separate window lets the host release its first, still buffering session. Only
        // change the display on the actual player window, once this screen has gone away.
        long deadline = android.os.SystemClock.uptimeMillis() + 3700;
        message.postDelayed(new Runnable() {
            @Override public void run() {
                if (done) return;
                boolean released = Playback.released();
                if (hasWindowFocus() && !released && android.os.SystemClock.uptimeMillis() < deadline) {
                    message.postDelayed(this, 100);
                    return;
                }
                end(hasWindowFocus() && released);
            }
        }, 1950);
    }

    private void end(boolean complete) {
        if (done) return;
        done = true;
        if (!complete) PlayerPreparation.abortPrime();
        finish();
        overridePendingTransition(0, 0);
    }

    @Override public void onPause() {
        if (!done) end(false);
        super.onPause();
    }

    @Override public boolean onKeyDown(int key, KeyEvent event) {
        end(false);
        return true;
    }

    @Override public boolean onTouchEvent(android.view.MotionEvent event) {
        end(false);
        return true;
    }
}
