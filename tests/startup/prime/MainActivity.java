package com.amazon.ignitionshared;

import android.app.Activity;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.SurfaceView;
import android.view.WindowManager;
import android.widget.FrameLayout;
import dev.cadence.tv.Playback;

/** A synthetic TV menu with the same full-size view for previews and programmes. */
public final class MainActivity extends Activity {
    private static final String TAG = "RaccordStartTest";
    private final Handler ui = new Handler(Looper.getMainLooper());
    private MediaSession session;
    private int original, target, visits, focused;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        FrameLayout root = new FrameLayout(this);
        FrameLayout player = new FrameLayout(this);
        player.setId(getResources().getIdentifier("playback_surfaces_container","id",getPackageName()));
        player.addView(new SurfaceView(this));
        root.addView(player);
        setContentView(root);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        original = preference();
        target = getWindowManager().getDefaultDisplay().getMode().getModeId();
        session = new MediaSession(this, "lab");
    }

    private int preference() { return getWindow().getAttributes().preferredDisplayModeId; }

    private void state(int value) {
        Playback.state(session, new PlaybackState.Builder().setState(value, 0, 1).build());
    }

    @Override public void onResume() {
        super.onResume();
        if (++visits > 2) throw new AssertionError("Reopened the preparation screen");
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        // A cold TV emulator may take several seconds to focus a resumed window.
        if (!hasFocus || visits == focused) return;
        focused = visits;
        ui.postDelayed(() -> {
            if (!hasWindowFocus()) throw new AssertionError("Player is not in front");
            if (visits == 1) {
                state(PlaybackState.STATE_BUFFERING);
                Playback.videoRate(23.97);
                ui.postDelayed(() -> {
                    if (visits != 1 || preference() != original) throw new AssertionError("Switched on a preview");
                    state(PlaybackState.STATE_STOPPED);
                    Log.i(TAG, "Preview ignored");
                }, 900);
            } else {
                if (preference() != target) throw new AssertionError("Missing mode before second selection");
                Log.i(TAG, "Display ready");
            }
        }, visits == 1 ? 1700 : 3600);
    }

    @Override public boolean onKeyDown(int code, KeyEvent event) {
        if (code != KeyEvent.KEYCODE_DPAD_CENTER) return super.onKeyDown(code,event);
        state(PlaybackState.STATE_BUFFERING);
        Playback.videoRate(23.97);
        if (visits == 2) {
            state(PlaybackState.STATE_PLAYING);
            ui.postDelayed(() -> {
                if (preference() != target) throw new AssertionError("Unstable playback");
                state(PlaybackState.STATE_STOPPED);
                ui.postDelayed(() -> {
                    if (preference() != original) throw new AssertionError("Mode not restored");
                    Log.i(TAG, "PASS Prime");
                }, 2400);
            }, 1200);
        }
        return true;
    }

    @Override public void onPause() {
        state(PlaybackState.STATE_STOPPED);
        super.onPause();
    }

    @Override public void onDestroy() {
        Playback.closed(session);
        session.release();
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
