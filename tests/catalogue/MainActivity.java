package com.amazon.ignitionshared;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.util.Log;
import android.view.KeyEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

/**
 * Self-contained test UI. Package and class names match the explicit allowlist to exercise
 * the real extension. No Amazon code, images, network requests or accounts in this test.
 */
public final class MainActivity extends Activity implements SurfaceHolder.Callback {
    private FrameLayout player;
    private SurfaceView menu;
    private boolean marked = true;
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
            p.setColor(Color.WHITE);
            p.setTextSize(25);
            c.drawText("Menu de test",96,300,p);
            c.drawText("En option",145,487,p);
            c.drawText("Inclus",460,487,p);
            int x = marked ? 96 : 373;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3);
            c.drawRect(x - 5,403,x + 261,557,p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xfff8d545);
            c.drawRect(104,532,117,541,p);
            c.drawRect(108,527,113,528,p);
            c.drawRect(108,528,109,532,p);
            c.drawRect(112,528,113,532,p);
        } finally {
            holder.unlockCanvasAndPost(c);
        }
    }

    @Override public boolean onKeyDown(int code, KeyEvent event) {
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
