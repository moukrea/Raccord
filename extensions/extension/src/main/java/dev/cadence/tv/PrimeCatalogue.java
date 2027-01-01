package dev.cadence.tv;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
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
import java.util.function.IntConsumer;
import dev.cadence.core.PrimeTabs;

/**
 * Opt-in for the TV catalogue. The only possible source is the dedicated Ignite menu
 * inside this Activity, never a Window, playback surface, or another application.
 */
final class PrimeCatalogue implements Runnable {
    private final Activity host;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final HandlerThread worker = new HandlerThread("RaccordMenu", Process.THREAD_PRIORITY_BACKGROUND);
    private final Cover cover;
    private final PrimeTabs tabs;
    private final PrimeResume resume;
    private IntConsumer completion;
    private boolean interrupted;
    private PrimeMenu chrome = PrimeMenu.NONE;
    private final PrimeNavigation navigation;
    private long moving, scanned;
    private int blocked = KeyEvent.KEYCODE_UNKNOWN;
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

    PrimeCatalogue(Activity activity, PrimeTabs tabs, boolean autoResume) {
        host = activity;
        this.tabs = tabs;
        resume = autoResume ? new PrimeResume() : null;
        cover = new Cover(tabs);
        navigation = new PrimeNavigation(tabs);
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
        Log.i(Playback.TAG, tabs.enabled() ? "Prime menu filter requested" : "Prime resume check requested");
        worker.start();
        background = new Handler(worker.getLooper());
        ui.post(this);
    }

    void close() {
        if (closed) return;
        closed = true;
        generation++;
        cancel();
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

    private boolean browsing() {
        return Playback.menuSession() || (chrome.rail && Playback.menuPreview()
                && SystemClock.uptimeMillis() - scanned < 950);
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
                && browsing() && (player.getChildCount() == 0 ? !Playback.videoActive()
                    : PrimeSurfaces.previews(player, root) || PrimeSurfaces.retained(player, root)
                            || PrimeSurfaces.backdrop(player, root))
                && menu.isShown() && menu.getWidth() >= 640 && menu.getHeight() >= 360
                && root.getWidth() == menu.getWidth() && root.getHeight() == menu.getHeight()
                && Math.abs(9 * menu.getWidth() - 16 * menu.getHeight()) <= menu.getWidth() / 8
                && menu.getHolder().getSurface().isValid();
    }

    private void next(long delay) {
        ui.removeCallbacks(this);
        if (!closed && !pending) ui.postDelayed(this, delay);
    }

    private boolean readyForPress() {
        return !closed && original != null && window.getCallback() == wrapper && !cover.hasFocus()
                && !touch && blocked == KeyEvent.KEYCODE_UNKNOWN && held == KeyEvent.KEYCODE_UNKNOWN
                && Playback.menuSession() && (Playback.released() && !Playback.videoActive()
                        || PrimeSurfaces.backdrop(player, root));
    }

    PrimeResume.Press takePress() {
        return closed || resume == null ? null : resume.take(SystemClock.uptimeMillis());
    }

    // Called after the display has settled. Discard any work that started before this point.
    void verify(PrimeResume.Press press, IntConsumer done) {
        if (interrupted || resume == null || !readyForPress() || !resume.begin(press, SystemClock.uptimeMillis())) {
            done.accept(-1);
            return;
        }
        generation++;
        completion = done;
        ui.postDelayed(() -> { if (completion == done) complete(-1); }, PrimeResume.CONFIRM_MS);
        next(0);
    }

    private void cancel() {
        interrupted = true;
        completion = null;
        if (resume != null) resume.clear();
    }

    private void complete(int result) {
        IntConsumer done = completion;
        cancel();
        if (done != null) done.accept(result);
    }

    // Same menu callback, same short OK or Enter, once. No system input, coordinates or accessibility.
    boolean repeat(int code) {
        if ((code != KeyEvent.KEYCODE_DPAD_CENTER && code != KeyEvent.KEYCODE_ENTER)
                || !readyForPress() || !eligible()) return false;
        long now = SystemClock.uptimeMillis();
        Window.Callback receiver = original;
        receiver.dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0));
        receiver.dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0));
        return true;
    }

    private void reset(long delay) {
        generation++;
        if (resume != null) {
            resume.observe(null, null, 0, SystemClock.uptimeMillis());
            if (resume.checking()) complete(-1);
        }
        chrome = PrimeMenu.NONE;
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
            long sampled = SystemClock.uptimeMillis();
            boolean inspectPlay = resume != null && Playback.menuSession()
                    && (Playback.released() || PrimeSurfaces.backdrop(player, root));
            pending = true;
            if (!background.post(() -> request(stamp, source, buffer, sampled, inspectPlay))) {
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
    private void request(int stamp, SurfaceView source, Surface buffer, long sampled, boolean inspectPlay) {
        try {
            if (!closed && buffer.isValid()) {
                PixelCopy.request(buffer, scratch,
                        result -> inspect(stamp, source, result, sampled, inspectPlay), background);
                return;
            }
        } catch (RuntimeException | LinkageError | OutOfMemoryError ignored) {}
        ui.post(() -> publish(stamp, source, false, Collections.emptyList(), PrimeMenu.NONE, sampled, null));
    }

    private void inspect(int stamp, SurfaceView source, int result, long sampled, boolean inspectPlay) {
        List<PrimeGrid.Box> boxes = Collections.emptyList();
        boolean ok = false;
        PrimeAction action = null;
        PrimeMenu state = PrimeMenu.NONE;
        try {
            if (!closed && result == PixelCopy.SUCCESS) {
                scratch.getPixels(pixels, 0, PrimeGrid.W, 0, 0, PrimeGrid.W, PrimeGrid.H);
                state = PrimeMenu.scan(pixels);
                if (tabs.filter) boxes = PrimeGrid.scan(pixels, state);
                if (!state.top() && !state.expanded && !state.store && (inspectPlay || tabs.filter && state.rail)) {
                    PrimeLabel labels = PrimeTemplates.get();
                    if (inspectPlay) action = PrimeAction.scan(pixels, labels);
                    if (tabs.filter && state.rail && boxes.isEmpty()) {
                        PrimeGrid.Box offer = PrimeGrid.adFree(pixels, labels);
                        if (offer != null) boxes = Collections.singletonList(offer);
                    }
                }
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
        PrimeMenu menuState = state;
        PrimeAction play = action;
        ui.post(() -> publish(stamp, source, success, output, menuState, sampled, play));
    }

    private void publish(int stamp, SurfaceView source, boolean ok, List<PrimeGrid.Box> boxes,
            PrimeMenu state, long sampled, PrimeAction play) {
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
                Log.i(Playback.TAG, tabs.enabled() ? "Prime menu filter active" : "Prime resume check active");
                announced = true;
            }
            // A full-size Live TV preview can buffer on focus alone. Keep following the
            // menu only as long as its rail remains visible on the separate menu surface.
            if (!Playback.menuSession() && !state.rail) {
                reset(900);
                return;
            }
            // The player can change while the menu scan runs. Recheck its current geometry.
            if (PrimeSurfaces.retained(player, root) && !state.rail
                    && (!Playback.idleForMenu() || !PrimeGrid.hasMarkedRow(boxes))) {
                boxes = Collections.emptyList();
            }
            chrome = state;
            scanned = SystemClock.uptimeMillis();
            show(boxes);
            int arrow = tabs.enabled() ? navigation.step(state, scanned) : 0;
            if (arrow != 0) {
                move(arrow);
                return;
            }
            if (!matched && !boxes.isEmpty()) {
                matched = true;
                Log.i(Playback.TAG, "Prime menu offers recognized");
            }
            if (resume != null) {
                if (!readyForPress()) play = null;
                if (resume.checking()) {
                    int result = resume.verify(source, play, sampled, scanned);
                    if (result != 0) complete(result);
                } else resume.observe(source, play, sampled, scanned);
            }
            next(resume != null && resume.checking() ? 115 : scanned < moving ? 70 : play != null ? 190 : 375);
        } catch (RuntimeException | LinkageError | OutOfMemoryError problem) {
            close();
        }
    }

    // Only the active menu's own window. Navigation and verified resume are separate options.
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
        if (!tabs.enabled()) return;
        if (boxes.isEmpty() && !chrome.top() && !(chrome.rail && tabs.filter)) {
            cover.update(boxes, chrome);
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
        cover.update(boxes, chrome);
        panel.setVisibility(View.VISIBLE);
    }

    private Object dispatch(Object proxy, Method method, Object[] args) throws Throwable {
        if (!closed && args != null && args.length == 1) {
            if ("dispatchKeyEvent".equals(method.getName()) && args[0] instanceof KeyEvent
                    && key((KeyEvent) args[0])) return true;
            if ("dispatchTouchEvent".equals(method.getName()) && args[0] instanceof MotionEvent
                    && touch((MotionEvent) args[0])) return true;
            if ("onWindowFocusChanged".equals(method.getName()) && Boolean.FALSE.equals(args[0])) {
                cancel();
                reset(650);
            }
        }
        try {
            return method.invoke(original, args);
        } catch (InvocationTargetException problem) {
            throw problem.getCause();
        }
    }

    private static int direction(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT: return PrimeNavigation.LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return PrimeNavigation.RIGHT;
            case KeyEvent.KEYCODE_DPAD_UP: return PrimeNavigation.UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return PrimeNavigation.DOWN;
            default: return 0;
        }
    }

    private void move(int direction) {
        int code;
        switch (direction) {
            case PrimeNavigation.LEFT: code = KeyEvent.KEYCODE_DPAD_LEFT; break;
            case PrimeNavigation.RIGHT: code = KeyEvent.KEYCODE_DPAD_RIGHT; break;
            case PrimeNavigation.UP: code = KeyEvent.KEYCODE_DPAD_UP; break;
            case PrimeNavigation.DOWN: code = KeyEvent.KEYCODE_DPAD_DOWN; break;
            default: return;
        }
        if (closed || original == null || !eligible()) return;
        cancel();
        long now = SystemClock.uptimeMillis();
        moving = now + 850;
        original.dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0));
        original.dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0));
        next(112);
    }

    private boolean key(KeyEvent event) {
        int code = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        long now = SystemClock.uptimeMillis();
        if (resume != null) {
            if (completion != null || event.getRepeatCount() != 0 || !event.hasNoModifiers()
                    || event.isCanceled() || event.isLongPress() || held != KeyEvent.KEYCODE_UNKNOWN
                    || (code != KeyEvent.KEYCODE_DPAD_CENTER && code != KeyEvent.KEYCODE_ENTER)) cancel();
            else if (down && readyForPress() && eligible()) resume.down(menu, code, event.getDownTime(), now);
            else if (event.getAction() == KeyEvent.ACTION_UP) resume.up(code, event.getDownTime(), now);
            else cancel();
        }
        if (!tabs.enabled()) {
            if (down) reset(170);
            return false;
        }
        if (blocked == code && code != KeyEvent.KEYCODE_UNKNOWN) {
            if (!down) blocked = KeyEvent.KEYCODE_UNKNOWN;
            return true;
        }
        int arrow = direction(code);
        if (down && arrow != 0 && !closed && browsing()) {
            if (navigation.key(now - scanned < 950 ? chrome : PrimeMenu.NONE, arrow, now)) {
                blocked = code;
                return true;
            }
            moving = now + 1000;
            generation++;
            next(90);
            return false;
        }
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                || code == KeyEvent.KEYCODE_NUMPAD_ENTER || code == KeyEvent.KEYCODE_BUTTON_A) {
            if (down && event.getRepeatCount() == 0) {
                held = now - scanned < 950 && browsing() && cover.hasFocus()
                        ? code : KeyEvent.KEYCODE_UNKNOWN;
                navigation.reset();
                if (held != code) reset(210);
            }
            if (held == code) {
                if (!down) held = KeyEvent.KEYCODE_UNKNOWN;
                return true;
            }
        }
        if (down && ((code >= KeyEvent.KEYCODE_DPAD_UP && code <= KeyEvent.KEYCODE_DPAD_RIGHT)
                || code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_PAGE_DOWN
                || code == KeyEvent.KEYCODE_PAGE_UP)) {
            navigation.reset();
            reset(115);
        }
        return false;
    }

    private boolean touch(MotionEvent event) {
        cancel();
        if (!tabs.enabled()) {
            reset(230);
            return false;
        }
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
        private final Path arrows = new Path(), play = new Path(), eye = new Path();
        private final LinearGradient backdrop = new LinearGradient(130, 0, 1200, 300,
                new int[]{0xff030911, 0xff0a1a29, 0xff0b2630}, null, Shader.TileMode.CLAMP);
        private List<PrimeGrid.Box> boxes = Collections.emptyList();
        private final PrimeTabs tabs;
        private PrimeMenu menu = PrimeMenu.NONE;
        private final boolean french = "fr".equals(java.util.Locale.getDefault().getLanguage());
        private final String[] labels = french
                ? new String[]{"Accueil", "Films", "Séries", "Sport", "TV en direct", "prime", "Abonnements"}
                : new String[]{"Home", "Movies", "TV shows", "Sports", "Live TV", "prime", "Subscriptions"};

        Cover(PrimeTabs tabs) {
            this.tabs = tabs;
            paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            // Same monochrome paths as assets/logo.svg, in its 100-unit coordinate system.
            arrows.moveTo(17,53); arrows.lineTo(17,39); arrows.quadTo(17,25,31,25);
            arrows.lineTo(66,25); arrows.moveTo(57,16); arrows.lineTo(66,25); arrows.lineTo(57,34);
            arrows.moveTo(83,47); arrows.lineTo(83,61); arrows.quadTo(83,75,69,75);
            arrows.lineTo(34,75); arrows.moveTo(43,66); arrows.lineTo(34,75); arrows.lineTo(43,84);
            play.moveTo(42,41); play.quadTo(42,38,45,39.5f); play.lineTo(63,48);
            play.quadTo(66,50,63,52); play.lineTo(45,60.5f); play.quadTo(42,62,42,59); play.close();
            eye.moveTo(-12,0); eye.quadTo(-9,-5,-6,-6);
            eye.moveTo(-2,-7); eye.quadTo(6,-8,12,0); eye.lineTo(9,4);
            eye.moveTo(6,6); eye.quadTo(-4,11,-12,0);
            eye.moveTo(-10,-10); eye.lineTo(10,10);
        }

        void update(List<PrimeGrid.Box> value, PrimeMenu state) {
            if (menu.end == state.end && menu.selected == state.selected && menu.rail == state.rail
                    && menu.channelLeft == state.channelLeft && menu.channelFocused == state.channelFocused
                    && menu.expanded == state.expanded && menu.store == state.store && boxes.size() == value.size()) {
                boolean same = true;
                for (int i = 0; i < value.size(); i++) {
                    PrimeGrid.Box a = boxes.get(i), b = value.get(i);
                    if (a.left != b.left || a.right != b.right || a.top != b.top || a.bottom != b.bottom
                            || a.focused != b.focused || a.detail != b.detail || a.secondary != b.secondary) {
                        same = false;
                        break;
                    }
                }
                if (same) return;
            }
            boxes = value;
            menu = state;
            invalidateSelf();
        }

        boolean hasFocus() {
            if ((menu.store || menu.channelFocused) && tabs.filter
                    || menu.selected >= 0 && !tabs.visible(menu.selected)) return true;
            for (PrimeGrid.Box b : boxes) if (b.focused) return true;
            return false;
        }

        boolean hit(float x, float y) {
            if (getBounds().isEmpty()) return false;
            float cx = x * PrimeGrid.W / getBounds().width(), cy = y * PrimeGrid.H / getBounds().height();
            if (menu.top() && cy >= 30 && cy <= 74 && cx >= 84 && cx < menu.end) {
                return tabs.filter || menu.channelLeft == 0 || cx < menu.channelLeft
                        || !tabs.visible(PrimeTabs.SUBSCRIPTIONS) && cx >= menu.subscriptions - 11;
            }
            if (menu.rail && tabs.filter && (menu.expanded ? cx < 175 && cy > 430 && cy < 477
                    : cx < 73 && cy > 415 && cy < 456)) return true;
            for (PrimeGrid.Box b : boxes) {
                if (b.contains(x * PrimeGrid.W / getBounds().width(), y * PrimeGrid.H / getBounds().height())) {
                    return true;
                }
            }
            return false;
        }

        private void bar(Canvas canvas) {
            paint.setColor(0xff00040c);
            if (tabs.filter && menu.rail) {
                if (menu.expanded) canvas.drawRect(20,434,179,478,paint);
                else canvas.drawRoundRect(27,416,68,456,7,7,paint);
            }
            if (!menu.top()) return;
            paint.setTextSize(16);
            float size = 0;
            boolean preserve = !tabs.filter && menu.channelLeft != 0;
            int count = preserve ? PrimeTabs.SUBSCRIPTIONS : labels.length;
            for (int i = 0; i < count; i++) {
                if (tabs.visible(i)) size += paint.measureText(labels[i]) + 27;
            }
            float right = preserve ? menu.channelLeft : Math.max(menu.end + 6, 105 + size);
            canvas.drawRoundRect(82,26,right,78,12,12,paint);
            if (preserve && !tabs.visible(PrimeTabs.SUBSCRIPTIONS)) {
                canvas.drawRoundRect(menu.subscriptions - 11,26,menu.end + 6,78,10,10,paint);
            }
            float left = 96;
            for (int i = 0; i < count; i++) {
                if (!tabs.visible(i)) continue;
                boolean selected = i == menu.selected;
                float width = paint.measureText(labels[i]) + 21;
                if (selected) {
                    paint.setColor(i == PrimeTabs.PRIME ? 0xff0578ff : 0xfff1f1f1);
                    canvas.drawRoundRect(left,36,left + width,68,7,7,paint);
                }
                paint.setColor(!selected ? menu.selected < 0 ? 0xff9199a2 : 0xffd5dae0
                        : i == PrimeTabs.PRIME ? 0xffffffff : 0xff10212d);
                canvas.drawText(labels[i], left + width * .5f, 58, paint);
                left += width + 6;
            }
        }

        private void detail(Canvas c, PrimeGrid.Box box) {
            boolean carousel = box.top > 0;
            boolean banner = carousel && menu.top();
            float left = box.left + 42, mid = (box.top + box.bottom) * .5f;
            paint.setShader(backdrop);
            c.drawRect(box.left, banner ? 0 : box.top, box.right, box.bottom, paint);
            paint.setShader(null);
            int save = c.save();
            float scale = Math.min((box.bottom - box.top) * .008f, 3.2f);
            c.translate(box.right - 72 - scale * 100, mid - scale * 50);
            c.scale(scale,scale);
            paint.setColor(0xff183c45);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(6.6f);
            c.drawPath(arrows,paint);
            paint.setStyle(Paint.Style.FILL);
            c.drawPath(play,paint);
            c.restoreToCount(save);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setColor(0xff77c9bf);
            paint.setTextSize(17);
            c.drawText("Raccord", left, mid - 32, paint);
            paint.setColor(0xffe4edf4);
            paint.setTextSize(30);
            c.drawText(french ? "Offre masquée" : "Offer hidden", left, mid + 8, paint);
            paint.setTextSize(18);
            paint.setColor(0xffa7bac8);
            String next = carousel
                    ? (french ? "↓   Parcourir les titres" : "↓   Browse titles")
                    : (french ? "←   Choisir un autre titre   →" : "←   Choose another title   →");
            c.drawText(next,left,mid + 47,paint);
            paint.setTextAlign(Paint.Align.CENTER);
        }

        @Override public void draw(Canvas canvas) {
            int save = canvas.save();
            canvas.scale((float) getBounds().width() / PrimeGrid.W, (float) getBounds().height() / PrimeGrid.H);
            for (PrimeGrid.Box b : boxes) {
                if (b.detail) {
                    detail(canvas,b);
                    continue;
                }
                float x = (b.left + b.right) / 2f, y = (b.top + b.bottom) / 2f;
                if (b.secondary) {
                    paint.setColor(b.focused ? 0xff163239 : 0xff00040c);
                    canvas.drawRoundRect(b.left,b.top,b.right,b.bottom,7,7,paint);
                    if (b.focused) {
                        paint.setColor(0xffebfaf7);
                        paint.setTextSize(16);
                        canvas.drawText(french ? "↑   Offre masquée   ↓" : "↑   Offer hidden   ↓", x, y+5, paint);
                    }
                    continue;
                }
                paint.setColor(b.focused ? 0xff163239 : 0xff101c26);
                canvas.drawRoundRect(b.left, b.top, b.right, b.bottom, 7, 7, paint);
                if (b.right - b.left < 190 || b.bottom - b.top < 105) continue;
                int s = canvas.save();
                canvas.translate(x,b.focused ? y - 25 : y);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2);
                paint.setColor(b.focused ? 0xff84e4d3 : 0xff617987);
                canvas.drawPath(eye,paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.restoreToCount(s);
                if (b.focused) {
                    paint.setColor(0xffebfaf7);
                    paint.setTextSize(17);
                    canvas.drawText(french ? "Offre masquée" : "Offer hidden", x, y+9, paint);
                    paint.setColor(0xff9ed5d0);
                    paint.setTextSize(14);
                    canvas.drawText(french ? "←  Autre titre  →" : "←  Another title  →", x, y+34, paint);
                }
            }
            bar(canvas);
            canvas.restoreToCount(save);
        }
        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter filter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
