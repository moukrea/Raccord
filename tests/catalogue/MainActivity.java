package com.amazon.ignitionshared;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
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
    private boolean rail, navigation, side, sending, preview;
    private int index;
    private MediaSession session;
    private int confirmations;
    private static final String TAG = "RaccordMenuTest";

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        Settings.filter = true;
        Settings.hidden = (1 << 3) | (1 << 4);
        FrameLayout root = new FrameLayout(this);
        player = new FrameLayout(this);
        player.setId(getResources().getIdentifier("playback_surfaces_container", "id", getPackageName()));
        menu = new SurfaceView(this);
        menu.setZOrderMediaOverlay(true);
        menu.getHolder().setFormat(PixelFormat.TRANSLUCENT);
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
            if (navigation) {
                navigation(c);
                return;
            }
            c.drawColor(0xff090f17);
            if (preview) return;
            Paint p = new Paint();
            p.setColor(0xff384e73);
            c.drawRect(96,408,352,552,p);
            p.setColor(0xff13664f);
            c.drawRect(373,408,629,552,p);
            p.setColor(0xff5e3a73);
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

    private void navigation(Canvas c) {
        c.drawColor(preview ? Color.TRANSPARENT : 0xff090f17, PorterDuff.Mode.SRC);
        Paint p = new Paint();
        p.setColor(Color.WHITE);
        int[] centers = side ? new int[]{312,360,408,456,504} : new int[]{321,360,397,436};
        if (side) c.drawRect(22,centers[index]-20,186,centers[index]+20,p);
        for (int i = 0; i < centers.length; i++) {
            int y = centers[i];
            p.setColor(side && i == index ? 0xff090f17 : Color.WHITE);
            for (int x = 40; x < 53; x += 5) c.drawRect(x,y-6,x+2,y+7,p);
            if (side) {
                if (i == 3) p.setColor(0xffff0066);
                c.drawRect(82,y-8,161,y+8,p);
            }
        }
        if (side) return;
        c.drawRect(490,42,491,62,p);
        int[] bounds = {106,151,183,212,242,297,322,367,390,462,513,551,574,688};
        for (int i = 0; i < 7; i++) {
            int x = bounds[2*i], right = bounds[2*i+1];
            if (i == index) {
                p.setColor(i == 5 ? 0xff0578ff : Color.WHITE);
                c.drawRect(x-8,37,right+8,67,p);
            }
            p.setColor(i == index && i != 5 ? 0xff090f17 : Color.WHITE);
            if (i == 3 || i == 4 || i == 6) p.setColor(0xffff0066);
            c.drawRect(x,46,right,56,p);
            if (i == 5) c.drawRect(x+4,41,x+6,47,p);
        }
    }

    private void burst(int arrow) {
        sending = true;
        try {
            for (int i = 0; i < 12; i++) {
                for (int key : new int[]{arrow, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER}) {
                    for (int action : new int[]{KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP}) {
                        getWindow().getCallback().dispatchKeyEvent(new KeyEvent(action,key));
                    }
                }
            }
        } finally {
            sending = false;
        }
    }

    private void preview() {
        SurfaceView video = new SurfaceView(this);
        player.addView(video, menu.getWidth(),menu.getHeight());
        video.postDelayed(() -> {
            SurfaceHolder holder = video.getHolder();
            Canvas c = holder.lockCanvas();
            if (c == null) return;
            try { c.drawColor(0xff137961); }
            finally { holder.unlockCanvasAndPost(c); }
            preview = true;
            side = false;
            index = -1;
            drawMenu();
        },300);
    }

    private boolean navigate(int code, KeyEvent event) {
        switch (code) {
            case KeyEvent.KEYCODE_1: burst(KeyEvent.KEYCODE_DPAD_RIGHT); return true;
            case KeyEvent.KEYCODE_2: burst(KeyEvent.KEYCODE_DPAD_LEFT); return true;
            case KeyEvent.KEYCODE_3: side = true; index = 2; break;
            case KeyEvent.KEYCODE_4: burst(KeyEvent.KEYCODE_DPAD_DOWN); return true;
            case KeyEvent.KEYCODE_5: burst(KeyEvent.KEYCODE_DPAD_UP); return true;
            case KeyEvent.KEYCODE_6: preview(); return true;
            case KeyEvent.KEYCODE_7:
                navigation = rail = secondOffer = false;
                player.removeAllViews();
                drawMenu();
                menu.postDelayed(() -> {
                    if (menu.getTranslationX() == 0) Log.i(TAG,"Menu restored");
                },1800);
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_UP:
                // The fixture stops at the edge under test, even on a held key.
                index = Math.max(2,index - 1);
                break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_DOWN:
                index = Math.min(side ? 4 : 6,index + 1);
                break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (sending || index == 3 || !side && index == 4 || index == 6) {
                    Log.e(TAG,"Unexpected selection " + index);
                } else Log.i(TAG,(side ? "Side" : "Tab") + " accepted " + index);
                return true;
            default: return super.onKeyDown(code,event);
        }
        drawMenu();
        Log.i(TAG,"Focus " + index);
        return true;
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
        if (navigation) return navigate(code,event);
        if (code == KeyEvent.KEYCODE_0) {
            if (session != null) {
                Playback.closed(session);
                session.release();
                session = null;
            }
            player.removeAllViews();
            navigation = true;
            index = 2;
            drawMenu();
            return true;
        }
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
