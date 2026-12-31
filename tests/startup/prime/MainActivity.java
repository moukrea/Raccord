package com.amazon.ignitionshared;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.WindowManager;
import android.widget.FrameLayout;
import dev.cadence.tv.Playback;

/** A synthetic TV menu with the same full-size view for previews and programmes. */
public final class MainActivity extends Activity implements SurfaceHolder.Callback {
    private static final String TAG = "RaccordStartTest";
    private final Handler ui = new Handler(Looper.getMainLooper());
    private MediaSession session;
    private int original, target, visits, focused;
    private String scenario;
    private SurfaceView menu;
    private int presses;
    private boolean manual;
    private long returned;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        scenario = getIntent().getStringExtra("scenario");
        Settings.resume = !"off".equals(scenario);
        Settings.filter = "french".equals(scenario);
        FrameLayout root = new FrameLayout(this);
        FrameLayout player = new FrameLayout(this);
        player.setId(getResources().getIdentifier("playback_surfaces_container","id",getPackageName()));
        player.addView(new SurfaceView(this));
        root.addView(player);
        menu = new SurfaceView(this);
        menu.setZOrderMediaOverlay(true);
        menu.setId(getResources().getIdentifier("ignite_surface", "id", getPackageName()));
        root.addView(menu);
        menu.getHolder().addCallback(this);
        setContentView(root);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        original = preference();
        target = getWindowManager().getDefaultDisplay().getMode().getModeId();
        session = new MediaSession(this, "lab");
    }

    private int preference() { return getWindow().getAttributes().preferredDisplayModeId; }

    @Override public void surfaceCreated(SurfaceHolder holder) {}
    @Override public void surfaceDestroyed(SurfaceHolder holder) {}
    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        draw();
    }

    // All graphics and titles in this fixture are synthetic.
    private void draw() {
        SurfaceHolder holder = menu.getHolder();
        if (!holder.getSurface().isValid()) return;
        Canvas c = holder.lockCanvas();
        if (c == null) return;
        try {
            c.scale(c.getWidth() / 1280f, c.getHeight() / 720f);
            c.drawColor(0xff08101a);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
            p.setColor(Color.WHITE);
            p.setTextSize(32);
            c.drawText("Test programme", 96, 182, p);
            p.setTextSize(18);
            c.drawText(visits > 1 && "changed".equals(scenario) ? "Season 2, episode 5" : "Season 2, episode 4",
                    96, 290, p);
            c.drawRoundRect(96, 350, 256, 410, 7, 7, p);
            p.setColor(Color.BLACK);
            Path triangle = new Path();
            triangle.moveTo(117, 372);
            triangle.lineTo(130, 380);
            triangle.lineTo(117, 388);
            triangle.close();
            c.drawPath(triangle, p);
            c.drawText(Settings.filter ? "Reprendre" : "Resume", 143, 386, p);
            p.setColor(0xff007fff);
            c.drawCircle(104, 442, 7, p);
            p.setColor(0xff090e14);
            p.setStrokeWidth(2);
            c.drawLine(100, 442, 103, 445, p);
            c.drawLine(103, 445, 108, 439, p);
            p.setColor(Color.WHITE);
            p.setTextSize(14);
            c.drawText(Settings.filter ? "Inclus avec Prime" : "Included with Prime", 120, 447, p);
        } finally {
            holder.unlockCanvasAndPost(c);
        }
    }

    private void state(int value) {
        Playback.state(session, new PlaybackState.Builder().setState(value, 0, 1).build());
    }

    private boolean automatic() {
        return "same".equals(scenario) || "french".equals(scenario);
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
        draw();
        if (visits == 2) {
            returned = android.os.SystemClock.uptimeMillis();
            if ("cancel".equals(scenario)) {
                ui.postDelayed(() -> {
                    if (!hasWindowFocus() || preference() != target) throw new AssertionError("Missing switch");
                    long time = android.os.SystemClock.uptimeMillis();
                    for (int action : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
                        getWindow().getCallback().dispatchKeyEvent(
                                new KeyEvent(time, time, action, KeyEvent.KEYCODE_DPAD_RIGHT, 0));
                    }
                }, 1300);
            }
        }
        ui.postDelayed(() -> {
            if (!hasWindowFocus()) throw new AssertionError("Player is not in front");
            if (visits == 1) {
                state(PlaybackState.STATE_BUFFERING);
                Playback.videoRate(23.97);
                ui.postDelayed(() -> {
                    if (visits != 1 || preference() != original) throw new AssertionError("Switched on a preview");
                    state(PlaybackState.STATE_STOPPED);
                    Log.i(TAG, "Preview ignored");
                    ui.postDelayed(() -> Log.i(TAG, "Ready to select"), 2000);
                }, 900);
            } else {
                if ("cancel".equals(scenario)) {
                    if (presses != 1 || preference() != original) throw new AssertionError("Cancellation ignored");
                    Log.i(TAG, "PASS Prime cancel");
                    return;
                }
                if (preference() != target) throw new AssertionError("Missing mode before second selection");
                if (!automatic()) {
                    if (presses != 1) throw new AssertionError("Unexpected second selection");
                    manual = true;
                    Log.i(TAG, "Display ready");
                }
            }
        }, visits == 1 ? 1700 : automatic() ? 2500 : 5400);
    }

    @Override public boolean onKeyDown(int code, KeyEvent event) {
        return code == KeyEvent.KEYCODE_DPAD_CENTER || super.onKeyDown(code, event);
    }

    @Override public boolean onKeyUp(int code, KeyEvent event) {
        if (code != KeyEvent.KEYCODE_DPAD_CENTER) return super.onKeyUp(code, event);
        if (++presses != visits || presses > 2) throw new AssertionError("Repeated selection");
        if (visits == 2 && (!manual && !automatic()
                || android.os.SystemClock.uptimeMillis() - returned < 2500 || preference() != target)) {
            throw new AssertionError("Unexpected or premature resume");
        }
        state(PlaybackState.STATE_BUFFERING);
        Playback.videoRate(23.97);
        if (visits == 2) {
            state(PlaybackState.STATE_PLAYING);
            ui.postDelayed(() -> {
                if (preference() != target) throw new AssertionError("Unstable playback");
                state(PlaybackState.STATE_STOPPED);
                ui.postDelayed(() -> {
                    if (preference() != original) throw new AssertionError("Mode not restored");
                    Log.i(TAG, "PASS Prime " + scenario);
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
