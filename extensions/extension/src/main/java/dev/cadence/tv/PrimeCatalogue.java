package dev.cadence.tv;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.Process;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.PixelCopy;
import android.view.Surface;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Opt-in for the TV catalogue. The only possible source is the dedicated Ignite menu
 * inside this Activity, never a Window, playback surface, or another application.
 */
final class PrimeCatalogue implements Runnable {
    private final Activity host;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final HandlerThread worker = new HandlerThread("RaccordMenu", Process.THREAD_PRIORITY_BACKGROUND);
    private final Cover cover = new Cover();
    private final View root;
    private final Window window;
    private Handler background;
    private Window.Callback original, wrapper;
    private View panel;
    private SurfaceView menu;
    private ViewGroup player;
    private Bitmap scratch;
    private int[] pixels;
    private int generation;
    private int held = KeyEvent.KEYCODE_UNKNOWN;
    private boolean touch, pending, announced, reported, matched;
    private volatile boolean closed;

    PrimeCatalogue(Activity activity) {
        host = activity;
        window = host.getWindow();
        root = window.getDecorView();
    }

    void start() {
        String name = host.getApplicationInfo().packageName;
        if (!"dev.cadence.alt.prime".equals(name) && !"com.amazon.amazonvideo.livingroom".equals(name)) return;
        // Android can report the Leanback launcher alias while the runtime class is MainActivity.
        String activity = host.getClass().getName();
        if (!"com.amazon.ignition.IgnitionActivity".equals(activity)
                && !"com.amazon.ignitionshared.MainActivity".equals(activity)) return;
        Log.i(Playback.TAG, "Prime menu filter requested");
        worker.start();
        background = new Handler(worker.getLooper());
        ui.post(this);
    }

    void close() {
        if (closed) return;
        closed = true;
        generation++;
        ui.removeCallbacks(this);
        try {
            if (wrapper != null && window.getCallback() == wrapper) window.setCallback(original);
        } catch (RuntimeException | LinkageError ignored) {}
        try {
            if (panel != null) {
                panel.setVisibility(View.GONE);
                host.getWindowManager().removeViewImmediate(panel);
                panel = null;
            }
        } catch (RuntimeException | LinkageError ignored) {}
        // If a PixelCopy is pending its callback owns the bitmap until Android returns it.
        if (!pending) release();
    }

    private void release() {
        if (scratch != null && !scratch.isRecycled()) scratch.recycle();
        scratch = null;
        pixels = null;
        worker.quitSafely();
    }

    private void discover(View v) {
        String id = PrimeSurfaces.id(v);
        if (v instanceof SurfaceView && "ignite_surface".equals(id)) menu = (SurfaceView) v;
        if (v instanceof ViewGroup && "playback_surfaces_container".equals(id)) player = (ViewGroup) v;
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++) discover(group.getChildAt(i));
        }
    }

    private boolean eligible() {
        if (closed || host.isDestroyed() || host.isFinishing() || !host.hasWindowFocus()
                || host.isInPictureInPictureMode() || host.isInMultiWindowMode()
                || (window.getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0) return false;
        if (menu == null || !menu.isAttachedToWindow() || player == null || !player.isAttachedToWindow()) {
            menu = null;
            player = null;
            discover(root);
        }
        return menu != null && player != null && menu.getParent() == player.getParent()
                && (player.getChildCount() == 0 ? !Playback.videoActive() : PrimeSurfaces.previews(player, root)
                    || (PrimeSurfaces.retained(player, root) && Playback.idleForMenu()))
                && menu.isShown() && menu.getWidth() >= 640 && menu.getHeight() >= 360
                && root.getWidth() == menu.getWidth() && root.getHeight() == menu.getHeight()
                && Math.abs(9 * menu.getWidth() - 16 * menu.getHeight()) <= menu.getWidth() / 8
                && menu.getHolder().getSurface().isValid();
    }

    private void next(long delay) {
        ui.removeCallbacks(this);
        if (!closed && !pending) ui.postDelayed(this, delay);
    }

    private void reset(long delay) {
        generation++;
        show(Collections.emptyList());
        next(delay);
    }

    @Override public void run() {
        if (pending || closed) return;
        try {
            if (!eligible()) {
                if (!reported && host.hasWindowFocus() && menu != null && player != null) {
                    reported = true;
                    Log.i(Playback.TAG, "Waiting for a compatible menu");
                }
                reset(900);
                return;
            }
            if (original == null) installCallback();
            if (window.getCallback() != wrapper) {
                reset(1000);
                return;
            }
            if (scratch == null) {
                scratch = Bitmap.createBitmap(PrimeGrid.W, PrimeGrid.H, Bitmap.Config.ARGB_8888);
                pixels = new int[PrimeGrid.W * PrimeGrid.H];
            }
            int stamp = generation;
            SurfaceView source = menu;
            Surface buffer = source.getHolder().getSurface();
            pending = true;
            if (!background.post(() -> request(stamp, source, buffer))) {
                pending = false;
                close();
            }
        } catch (IllegalArgumentException temporary) {
            pending = false;
            reset(1300);
        } catch (RuntimeException | LinkageError | OutOfMemoryError problem) {
            pending = false;
            close();
            Log.w(Playback.TAG, "Catalogue unavailable in this menu");
        }
    }

    // On API 26–30 a request can block the caller. Keep the remote responsive.
    private void request(int stamp, SurfaceView source, Surface buffer) {
        try {
            if (!closed && buffer.isValid()) {
                PixelCopy.request(buffer, scratch, result -> inspect(stamp, source, result), background);
                return;
            }
        } catch (RuntimeException | LinkageError | OutOfMemoryError ignored) {}
        ui.post(() -> publish(stamp, source, false, Collections.emptyList()));
    }

    private void inspect(int stamp, SurfaceView source, int result) {
        List<PrimeGrid.Box> boxes = Collections.emptyList();
        boolean ok = false;
        try {
            if (!closed && result == PixelCopy.SUCCESS) {
                scratch.getPixels(pixels, 0, PrimeGrid.W, 0, 0, PrimeGrid.W, PrimeGrid.H);
                boxes = PrimeGrid.scan(pixels);
                ok = true;
            }
        } catch (RuntimeException | LinkageError | OutOfMemoryError ignored) {
            // Unsupported surface / memory pressure. Leave the menu usable.
        } finally {
            Arrays.fill(pixels, 0);
            scratch.eraseColor(0);
        }
        List<PrimeGrid.Box> output = boxes;
        boolean success = ok;
        ui.post(() -> publish(stamp, source, success, output));
    }

    private void publish(int stamp, SurfaceView source, boolean ok, List<PrimeGrid.Box> boxes) {
        pending = false;
        if (closed) { release(); return; }
        try {
            if (stamp != generation) { next(125); return; }
            if (!eligible() || source != menu || !ok || window.getCallback() != wrapper) {
                if (!ok && !reported) {
                    reported = true;
                    Log.i(Playback.TAG, "Menu surface unavailable");
                }
                reset(ok ? 500 : 2400);
                return;
            }
            if (!announced) {
                Log.i(Playback.TAG, "Prime menu filter active");
                announced = true;
            }
            // The player can change while the menu scan runs. Recheck its current geometry.
            if (PrimeSurfaces.retained(player, root) && !PrimeGrid.hasMarkedRow(boxes)) {
                boxes = Collections.emptyList();
            }
            show(boxes);
            if (!matched && !boxes.isEmpty()) {
                matched = true;
                Log.i(Playback.TAG, "Prime menu offers recognized");
            }
            next(480);
        } catch (RuntimeException | LinkageError | OutOfMemoryError problem) {
            close();
        }
    }

    // Only the active menu's own window. Never synthesize selections, back presses or purchases.
    private void installCallback() {
        original = window.getCallback();
        if (original == null) throw new IllegalStateException();
        wrapper = (Window.Callback) Proxy.newProxyInstance(PrimeCatalogue.class.getClassLoader(),
                new Class<?>[] { Window.Callback.class }, this::dispatch);
        window.setCallback(wrapper);
    }

    // Some devices clip ViewOverlay to a transparent hole reserved for the SurfaceView.
    // Use a non-interactive child panel tied to this window only, without overlay permission.
    private void show(List<PrimeGrid.Box> boxes) {
        if (boxes.isEmpty()) {
            cover.update(boxes);
            if (panel != null) panel.setVisibility(View.GONE);
            return;
        }
        if (panel == null) {
            View view = new View(host);
            view.setFocusable(false);
            view.setClickable(false);
            view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            view.setBackground(cover);
            WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_PANEL,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            p.gravity = Gravity.TOP | Gravity.START;
            p.token = root.getWindowToken();
            if (p.token == null) return;
            p.setTitle("RaccordMenu");
            host.getWindowManager().addView(view, p);
            panel = view;
        }
        cover.setBounds(0, 0, root.getWidth(), root.getHeight());
        cover.update(boxes);
        panel.setVisibility(View.VISIBLE);
    }

    private Object dispatch(Object proxy, Method method, Object[] args) throws Throwable {
        if (!closed && args != null && args.length == 1) {
            if ("dispatchKeyEvent".equals(method.getName()) && args[0] instanceof KeyEvent
                    && key((KeyEvent) args[0])) return true;
            if ("dispatchTouchEvent".equals(method.getName()) && args[0] instanceof MotionEvent
                    && touch((MotionEvent) args[0])) return true;
            if ("onWindowFocusChanged".equals(method.getName()) && Boolean.FALSE.equals(args[0])) reset(650);
        }
        try {
            return method.invoke(original, args);
        } catch (InvocationTargetException problem) {
            throw problem.getCause();
        }
    }

    private boolean key(KeyEvent event) {
        int code = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                || code == KeyEvent.KEYCODE_NUMPAD_ENTER || code == KeyEvent.KEYCODE_BUTTON_A) {
            if (down && event.getRepeatCount() == 0) {
                held = cover.hasFocus() ? code : KeyEvent.KEYCODE_UNKNOWN;
                if (held != code) reset(210);
            }
            if (held == code) {
                if (!down) held = KeyEvent.KEYCODE_UNKNOWN;
                return true;
            }
        }
        if (down && ((code >= KeyEvent.KEYCODE_DPAD_UP && code <= KeyEvent.KEYCODE_DPAD_RIGHT)
                || code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_PAGE_DOWN
                || code == KeyEvent.KEYCODE_PAGE_UP)) reset(185);
        return false;
    }

    private boolean touch(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            touch = cover.hit(event.getX(), event.getY());
            if (!touch) reset(230);
        }
        boolean consume = touch;
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) touch = false;
        return consume;
    }

    private static final class Cover extends Drawable {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private List<PrimeGrid.Box> boxes = Collections.emptyList();

        Cover() {
            paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            paint.setTextAlign(Paint.Align.CENTER);
        }

        void update(List<PrimeGrid.Box> value) {
            if (boxes.size() == value.size()) {
                boolean same = true;
                for (int i = 0; i < value.size(); i++) {
                    PrimeGrid.Box a = boxes.get(i), b = value.get(i);
                    if (a.left != b.left || a.right != b.right || a.top != b.top || a.bottom != b.bottom
                            || a.focused != b.focused || a.detail != b.detail) { same = false; break; }
                }
                if (same) return;
            }
            boxes = value;
            invalidateSelf();
        }

        boolean hasFocus() {
            for (PrimeGrid.Box b : boxes) if (b.focused) return true;
            return false;
        }

        boolean hit(float x, float y) {
            if (getBounds().isEmpty()) return false;
            for (PrimeGrid.Box b : boxes) {
                if (b.contains(x * PrimeGrid.W / getBounds().width(), y * PrimeGrid.H / getBounds().height())) {
                    return true;
                }
            }
            return false;
        }

        @Override public void draw(Canvas canvas) {
            if (boxes.isEmpty()) return;
            int save = canvas.save();
            canvas.scale((float) getBounds().width() / PrimeGrid.W, (float) getBounds().height() / PrimeGrid.H);
            boolean french = "fr".equals(java.util.Locale.getDefault().getLanguage());
            for (PrimeGrid.Box b : boxes) {
                float x = (b.left + b.right) / 2f, y = (b.top + b.bottom) / 2f;
                paint.setColor(b.focused ? 0xff163239 : 0xff101c26);
                float r = b.detail ? 0 : 7;
                canvas.drawRoundRect(b.left, b.top, b.right, b.bottom, r, r, paint);
                if (b.right - b.left < 190 || b.bottom - b.top < 105) continue;
                paint.setColor(b.focused ? 0xff7ee4d0 : 0xff49626f);
                canvas.drawRoundRect(x-13, y-18, x+13, y-14, 2, 2, paint);
                paint.setColor(b.focused ? 0xffebfaf7 : 0xff95aab4);
                paint.setTextSize(b.detail ? 23 : 17);
                canvas.drawText(french ? "Offre masquée" : "Offer hidden", x, y+14, paint);
                if (b.focused) {
                    paint.setColor(0xff9ed5d0);
                    paint.setTextSize(b.detail ? 18 : 14);
                    canvas.drawText(french ? "←  Autre titre  →" : "←  Another title  →", x, y+38, paint);
                }
            }
            canvas.restoreToCount(save);
        }
        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter filter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
