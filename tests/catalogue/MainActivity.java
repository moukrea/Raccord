package com.amazon.ignitionshared;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.util.Log;
import android.view.KeyEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

import dev.cadence.tv.Playback;

/**
 * Self-contained test UI. Package and class names match the explicit allowlist to exercise
 * the real extension. No Amazon code, images, network requests or accounts in this test.
 */
public final class MainActivity extends Activity implements SurfaceHolder.Callback {
    private FrameLayout player;
    private SurfaceView menu;
    private boolean marked = true;
    private boolean secondOffer;
    private boolean rail;
    private MediaSession session;
    private int confirmations;
    private static final String TAG = "RaccordMenuTest";

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout root = new FrameLayout(this);
        player = new FrameLayout(this);
        player.setId(getResources().getIdentifier("playback_surfaces_container", "id", getPackageName()));
        menu = new SurfaceView(this);
        menu.setZOrderMediaOverlay(true);
        menu.setId(getResources().getIdentifier("ignite_surface", "id", getPackageName()));
        root.addView(player);
        root.addView(menu);
        menu.getHolder().addCallback(this);
        setContentView(root);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private void drawMenu() {
        SurfaceHolder holder = menu.getHolder();
        if (!holder.getSurface().isValid()) return;
        Canvas c = holder.lockCanvas();
        if (c == null) return;
        try {
            c.scale(c.getWidth() / 1280f, c.getHeight() / 720f);
            c.drawColor(0xff090f17);
            Paint p = new Paint();
            p.setColor(0xff384e73);
            c.drawRect(96,408,352,552,p);
            c.drawRect(373,408,629,552,p);
            c.drawRect(651,408,907,552,p);
            p.setColor(Color.WHITE);
            if (rail) {
                for (int y : new int[]{321,360,397,436}) for (int x = 40; x < 53; x += 5) {
                    c.drawRect(x,y-6,x+2,y+7,p);
                }
            }
            p.setTextSize(25);
            c.drawText("Test menu",96,300,p);
            c.drawText("Extra",145,487,p);
            c.drawText("Included",460,487,p);
            int x = marked ? 96 : 373;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3);
            c.drawRect(x - 5,403,x + 261,557,p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xfff8d545);
            marker(c, p, 110);
            if (secondOffer) marker(c, p, 665);
        } finally {
            holder.unlockCanvasAndPost(c);
        }
    }

    private static void marker(Canvas c, Paint p, int x) {
        c.drawRect(x-6,532,x+7,541,p);
        c.drawRect(x-2,527,x+3,528,p);
        c.drawRect(x-2,528,x-1,532,p);
        c.drawRect(x+2,528,x+3,532,p);
    }

    private void retained(int step) {
        if (session == null) {
            session = new MediaSession(this, "menu-fixture");
            player.removeAllViews();
            player.addView(new SurfaceView(this), menu.getWidth(), menu.getHeight());
        }
        secondOffer = step != 1;
        rail = step == 7 || step == 8;
        int state = step == 3 || step == 9 ? PlaybackState.STATE_PLAYING : step == 4 ? PlaybackState.STATE_PAUSED
                : step == 5 || step == 8 ? PlaybackState.STATE_BUFFERING : PlaybackState.STATE_STOPPED;
        Playback.state(session, new PlaybackState.Builder().setState(state, 0, 1).build());
        drawMenu();
        Log.i(TAG, "Retained surface step " + step);
    }

    @Override public void onDestroy() {
        if (session != null) {
            Playback.closed(session);
            session.release();
        }
        super.onDestroy();
    }

    @Override public boolean onKeyDown(int code, KeyEvent event) {
        if (code >= KeyEvent.KEYCODE_1 && code <= KeyEvent.KEYCODE_9) {
            retained(code - KeyEvent.KEYCODE_0);
            return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
            marked = code == KeyEvent.KEYCODE_DPAD_LEFT;
            drawMenu();
            Log.i(TAG, "Navigate: " + (marked ? "extra" : "included"));
            return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
            Log.i(TAG, "Confirmed: " + (++confirmations) + " " + (marked ? "extra" : "included"));
            return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_UP) {
            if (player.getChildCount() == 0) player.addView(new View(this));
            else if (player.getChildAt(0) instanceof SurfaceView) player.removeAllViews();
            else {
                player.removeAllViews();
                player.addView(new SurfaceView(this), menu.getWidth()/2, menu.getHeight()/2);
            }
            Log.i(TAG, "Player: " + player.getChildCount());
            return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
            int secure = WindowManager.LayoutParams.FLAG_SECURE;
            boolean enable = (getWindow().getAttributes().flags & secure) == 0;
            if (enable) getWindow().addFlags(secure);
            else getWindow().clearFlags(secure);
            Log.i(TAG, "Secure: " + enable);
            return true;
        }
        return super.onKeyDown(code, event);
    }

    @Override public void surfaceCreated(SurfaceHolder h) { drawMenu(); }
    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int height) { drawMenu(); }
    @Override public void surfaceDestroyed(SurfaceHolder h) {}
}
