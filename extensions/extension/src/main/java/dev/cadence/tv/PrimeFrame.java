package dev.cadence.tv;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;

/**
 * One presentation buffer owned by this menu window only. Holding the last
 * accepted frame during a skip prevents the outgoing and incoming bars from
 * ever blending. No text, launcher art or other chrome is drawn here.
 */
final class PrimeFrame extends View {
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Activity host;
    private final Rect bounds = new Rect();
    private Bitmap frame;
    private boolean attached, hold;
    private SurfaceView source;
    private float offset;

    PrimeFrame(Activity activity) {
        super(activity);
        host = activity;
        setFocusable(false);
        setClickable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setVisibility(GONE);
    }

    private boolean attach(View root) {
        if (attached) return true;
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_PANEL,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                // Keep the host surface alive while the accepted menu frame is opaque.
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START;
        p.windowAnimations = 0;
        p.token = root.getWindowToken();
        if (p.token == null) return false;
        p.setTitle("RaccordMenu");
        host.getWindowManager().addView(this,p);
        attached = true;
        return true;
    }

    boolean showing() { return attached && getVisibility() == VISIBLE; }

    // Keep the accepted menu unchanged until the next present(). A moving
    // trailer behind it stays visible through the same transparent pixels.
    // Ignite's menu is one SurfaceView. Its transparent areas expose a
    // separate, unmodified preview surface. Keep the menu producer alive
    // but move its rendering out of the window while the reflow is shown.
    // Never change a publisher-supplied transform or touch the player.
    private void restore() {
        if (source != null && source.getTranslationX() == offset) source.setTranslationX(0);
        source = null;
    }

    void present(View root, SurfaceView menu, int[] pixels, boolean solid) {
        if (!attach(root)) return;
        if (frame == null) frame = Bitmap.createBitmap(PrimeGrid.W, PrimeGrid.H, Bitmap.Config.ARGB_8888);
        frame.setPixels(pixels,0,PrimeGrid.W,0,0,PrimeGrid.W,PrimeGrid.H);
        if (source != menu || offset != menu.getWidth()) restore();
        if (source == null && menu.getTranslationX() == 0) {
            source = menu;
            offset = menu.getWidth();
            menu.setTranslationX(offset);
        }
        hold = solid || source == null || menu.getTranslationX() != offset;
        setVisibility(VISIBLE);
        invalidate();
    }

    void hide() {
        restore();
        if (!showing()) return;
        setVisibility(GONE);
        if (frame != null) frame.eraseColor(0);
    }

    void close() {
        hide();
        if (attached) host.getWindowManager().removeViewImmediate(this);
        attached = false;
        frame = null;
    }

    @Override protected void onDraw(Canvas canvas) {
        if (frame == null || !showing()) return;
        if (hold) canvas.drawColor(0xff00050d);
        bounds.set(0,0,getWidth(),getHeight());
        canvas.drawBitmap(frame,null,bounds,paint);
    }
}
