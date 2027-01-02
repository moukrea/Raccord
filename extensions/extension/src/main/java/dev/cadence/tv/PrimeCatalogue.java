package dev.cadence.tv;

import android.app.Activity;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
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
    private final HandlerThread worker = new HandlerThread("RaccordMenu", Process.THREAD_PRIORITY_DEFAULT + 2);
    private final PrimeFrame frame;
    private final PrimeReflow reflow;
    private final PrimeFocus focus;
    private final android.util.SparseBooleanArray consumed = new android.util.SparseBooleanArray();
    private final PrimeTabs tabs;
    private final PrimeResume resume;
    private IntConsumer completion;
    private boolean interrupted;
    private PrimeMenu chrome = PrimeMenu.NONE;
    private long moving, scanned;
    private final View root;
    private final Window window;
    private Handler background;
    private Window.Callback original, wrapper;
    private SurfaceView menu;
    private ViewGroup player;
    private Bitmap scratch;
    private int[] pixels;
    private int generation;
    private boolean touch, pending, announced, reported, matched;
    private volatile boolean closed;

    PrimeCatalogue(Activity activity, PrimeTabs tabs, boolean autoResume) {
        host = activity;
        this.tabs = tabs;
        resume = autoResume ? new PrimeResume() : null;
        frame = tabs.enabled() ? new PrimeFrame(activity) : null;
        reflow = tabs.enabled() ? new PrimeReflow() : null;
        focus = new PrimeFocus(tabs);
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
            if (frame != null) frame.close();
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
        return !closed && original != null && window.getCallback() == wrapper && !focus.blocksSelection(SystemClock.uptimeMillis())
                && !touch && consumed.size() == 0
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
        focus.reset();
        if (frame != null) frame.hide();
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
            boolean inspectPlay = resume != null && Playback.menuSession()
                    && (Playback.released() || PrimeSurfaces.backdrop(player, root));
            pending = true;
            if (!background.post(() -> request(stamp, source, buffer, inspectPlay))) {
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
    private void request(int stamp, SurfaceView source, Surface buffer, boolean inspectPlay) {
        // Time only the capture. A busy worker can spend a whole frame (or
        // longer) in the queue before it even requests the next menu buffer.
        long sampled = SystemClock.uptimeMillis();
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
                if (reflow != null && display(state,boxes)) {
                    reflow.compose(pixels,state,boxes,tabs);
                }
                ok = true;
            }
        } catch (RuntimeException | LinkageError | OutOfMemoryError ignored) {
            // Unsupported surface / memory pressure. Leave the menu usable.
        } finally {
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
        if (closed) { if (pixels != null) Arrays.fill(pixels,0); release(); return; }
        try {
            if (stamp != generation) { next(20); return; }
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
            scanned = SystemClock.uptimeMillis();
            if (frame != null) {
                int action = focus.frame(state,boxes,sampled,scanned);
                if (action == PrimeFocus.WAIT) { next(36); return; }
                if (action != PrimeFocus.PUBLISH) { move(action); return; }
                if (display(state,boxes)) frame.present(root,source,pixels,!state.rail || PrimeReflow.hero(boxes));
                else frame.hide();
                int queued = focus.takeQueued(state,scanned);
                if (queued != 0) { chrome = state; move(queued); return; }
            }
            chrome = state;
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
            next(resume != null && resume.checking() ? 115 : scanned < moving ? 56 :
                    play != null ? 190 : frame != null && frame.showing() ? 110 : 200);
        } catch (RuntimeException | LinkageError | OutOfMemoryError problem) {
            close();
        } finally {
            // No new worker request can start until this main-thread turn completes.
            if (pixels != null) Arrays.fill(pixels,0);
        }
    }

    private boolean display(PrimeMenu state, List<PrimeGrid.Box> boxes) {
        return state.top() || tabs.filter && (state.rail || !boxes.isEmpty());
    }

    // Only the active menu's own window. Navigation and verified resume are separate options.
    private void installCallback() {
        original = window.getCallback();
        if (original == null) throw new IllegalStateException();
        wrapper = (Window.Callback) Proxy.newProxyInstance(PrimeCatalogue.class.getClassLoader(),
                new Class<?>[] { Window.Callback.class }, this::dispatch);
        window.setCallback(wrapper);
    }

    private Object dispatch(Object proxy, Method method, Object[] args) throws Throwable {
        if (!closed && args != null && args.length == 1) {
            if ("dispatchKeyEvent".equals(method.getName()) && args[0] instanceof KeyEvent
                    && key((KeyEvent) args[0])) return true;
            if ("dispatchTouchEvent".equals(method.getName()) && args[0] instanceof MotionEvent
                    && touch((MotionEvent) args[0])) return true;
            if ("onWindowFocusChanged".equals(method.getName()) && Boolean.FALSE.equals(args[0])) {
                consumed.clear();
                touch = false;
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
        moving = now + 600;
        original.dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0));
        original.dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0));
        next(90);
    }

    private static boolean select(int code) {
        return code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                || code == KeyEvent.KEYCODE_NUMPAD_ENTER || code == KeyEvent.KEYCODE_BUTTON_A
                || code == KeyEvent.KEYCODE_MEDIA_PLAY || code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
    }

    private boolean key(KeyEvent event) {
        int code = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        long now = SystemClock.uptimeMillis();
        int arrow = direction(code);
        if (down && event.getRepeatCount() == 0) consumed.delete(code);
        if (!down && consumed.get(code)) {
            consumed.delete(code);
            return true;
        }
        // Only handle the active, supported menu. In particular never take the
        // controls of the player, PIN prompt, system installer or secure window.
        boolean filtering = frame != null && !closed && eligible();
        if (down && filtering && select(code) && (focus.blocksSelection(now) || consumed.get(code))) {
            cancel();
            consumed.put(code,true);
            next(0);
            return true;
        }
        if (resume != null) {
            if (completion != null || event.getRepeatCount() != 0 || !event.hasNoModifiers()
                    || event.isCanceled() || event.isLongPress() || consumed.size() != 0
                    || (code != KeyEvent.KEYCODE_DPAD_CENTER && code != KeyEvent.KEYCODE_ENTER)) cancel();
            else if (down && readyForPress() && eligible()) resume.down(menu,code,event.getDownTime(),now);
            else if (event.getAction() == KeyEvent.ACTION_UP) resume.up(code,event.getDownTime(),now);
            else cancel();
        }
        if (!down) return false;
        if (!filtering) {
            reset(150);
            return false;
        }
        if (arrow != 0 && (focus.protectedPage() || focus.busy() || consumed.get(code))) {
            consumed.put(code,true);
            if (focus.arrow(chrome,arrow,event.getRepeatCount() > 0,now)) {
                generation++;
                move(arrow);
            }
            return true;
        }
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_PAGE_DOWN
                || code == KeyEvent.KEYCODE_PAGE_UP || arrow != 0 || select(code)) {
            if (focus.protectedPage() || focus.busy()) {
                focus.dismiss(now);
                moving = now + 800;
                generation++;
                next(90);
            } else {
                // A key can arrive just as the first menu is being produced.
                // Keep an in-flight sample and request a new one immediately.
                // Debouncing by restarting the timer on every arrow leaves
                // the original bar interactive for the entire key repeat.
                moving = now + 800;
                next(0);
            }
        }
        return false;
    }

    private boolean touch(MotionEvent event) {
        cancel();
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            // The reflowed positions do not correspond to native hit areas.
            // Never send a pointer at an underlying offer or translate it into a tap.
            touch = frame != null && (frame.showing() || focus.busy()) && eligible();
            if (!touch) reset(190);
        }
        boolean consume = touch;
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) touch = false;
        return consume;
    }
}
