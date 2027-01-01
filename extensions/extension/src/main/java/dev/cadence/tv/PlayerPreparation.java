package dev.cadence.tv;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Display;
import android.view.View;
import android.view.WindowManager;

import java.lang.ref.WeakReference;

import dev.cadence.core.Rates.Mode;

/**
 * Short, one-use transition between discovering a rate and entering a player at that rate.
 * UI thread only. No persistent media identifiers, external intents or global display settings.
 */
final class PlayerPreparation {
    static final String PLAYER = "com.bamtechmedia.dominguez.player.ui.playback.PlaybackActivity";
    private static final String MAIN = "com.bamtechmedia.dominguez.main.MainActivity";
    private static final long DEADLINE_MS = 7800;

    private static PlayerPreparation pending;
    private static WeakReference<Activity> second = new WeakReference<>(null);
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final long deadline = SystemClock.uptimeMillis() + DEADLINE_MS;
    private final int task;
    private final WeakReference<Activity> source;
    final Mode target;
    final double fps;
    final boolean prime;
    PrimeResume.Press press;
    private Intent launch;
    private WeakReference<Activity> host;
    private View waiting;
    private int original;
    private boolean modeSet;

    private PlayerPreparation(Activity a, Mode next, double rate, boolean isPrime) {
        source = new WeakReference<>(a);
        target = next;
        fps = rate;
        task = a.getTaskId();
        prime = isPrime;
    }

    /** Only a known full-screen player that actually used the supported launch entry point. */
    private static WeakReference<View> playback = new WeakReference<>(null);

    static void start(Activity a, Mode next, double rate, boolean isPrime, PrimeResume.Press press) {
        if (pending != null) return;
        PlayerPreparation p = new PlayerPreparation(a, next, rate, isPrime);
        p.press = press;
        if (!isPrime) {
            View view = playback.get();
            if (second.get() == a || view == null || view.getRootView() != a.getWindow().getDecorView()) return;
            Intent in = a.getIntent();
            ComponentName dest = in == null ? null : in.getComponent();
            if (dest == null || !PLAYER.equals(dest.getClassName())
                    || !a.getApplicationInfo().packageName.equals(dest.getPackageName())) return;
            // Keep the host's own explicit intent opaque, for this transition only.
            p.launch = new Intent(in).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
        }
        pending = p;
        p.ui.postDelayed(p::cancel, DEADLINE_MS);
        try {
            if (isPrime) {
                Intent screen = new Intent();
                screen.setClassName(a.getApplicationInfo().packageName, PrepareScreen.class.getName());
                screen.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
                screen.putExtra("hz", next.hz);
                screen.putExtra("resume", press != null);
                a.startActivity(screen);
            } else {
                // Return before the first decoder starts. Reopen only from this task's own
                // foreground MainActivity, once the probe has been released by the app.
                a.finish();
            }
            a.overridePendingTransition(0, 0);
        } catch (RuntimeException | LinkageError e) {
            p.cancel();
            Log.w(Playback.TAG, "Preparation unavailable");
        }
    }

    static void abortPrime() {
        if (pending != null && pending.prime) pending.cancel();
    }

    // A second gesture can arrive between requesting the preparation screen and onPause.
    static void input(Activity a) {
        PlayerPreparation p = pending;
        if (p != null && p.prime && p.source.get() == a) p.press = null;
        if (returning(a)) left(a);
    }

    private void cancel() {
        if (pending != this) return;
        pending = null;
        press = null;
        launch = null;
        waiting = null;
        Activity a = host == null ? null : host.get();
        if (a != null && modeSet && !a.isDestroyed()) {
            try {
                WindowManager.LayoutParams params = a.getWindow().getAttributes();
                if (params.preferredDisplayModeId == target.id) {
                    params.preferredDisplayModeId = original;
                    a.getWindow().setAttributes(params);
                }
            } catch (RuntimeException | LinkageError ignored) {}
        }
    }

    private boolean valid(Activity a) {
        return pending == this && SystemClock.uptimeMillis() < deadline && a.getTaskId() == task
                && !a.isFinishing() && !a.isDestroyed() && !a.isInPictureInPictureMode()
                && !a.isInMultiWindowMode();
    }

    static boolean returning(Activity a) {
        return pending != null && pending.launch != null && pending.host != null && pending.host.get() == a;
    }

    void abandon() {
        if (waiting == null) return;
        waiting = null;
        // A paused launch whose player was never handed its request would reopen to
        // a blank window when the user returns from the launcher. Return to details.
        Activity a = host == null ? null : host.get();
        if (a != null && !a.isFinishing() && !a.isDestroyed()) a.finish();
    }

    private void openPlayer(Activity a) {
        if (pending != this) return;
        try {
            if (launch == null || !valid(a) || host == null || host.get() != a) {
                cancel();
                return;
            }
            if (!a.hasWindowFocus() || !Playback.released()) {
                ui.postDelayed(() -> openPlayer(a), 90);
                return;
            }
            Intent request = launch;
            launch = null;
            host = null;
            a.startActivity(request);
            a.overridePendingTransition(0, 0);
        } catch (RuntimeException | LinkageError e) { cancel(); }
    }

    /** Arm the preference before the second window is first shown. */
    static void created(Activity a) {
        PlayerPreparation p = pending;
        if (p == null || p.prime || p.launch != null || !PLAYER.equals(a.getClass().getName())) return;
        // Even if the new version of the host has changed its view or launch order,
        // the replacement must never trigger a third attempt.
        second = new WeakReference<>(a);
        try {
            if (!p.valid(a) || p.source.get() == a || p.host != null) {
                p.cancel();
                return;
            }
            p.host = new WeakReference<>(a);
            WindowManager.LayoutParams params = a.getWindow().getAttributes();
            p.original = params.preferredDisplayModeId;
            params.preferredDisplayModeId = p.target.id;
            a.getWindow().setAttributes(params);
            p.modeSet = true;
        } catch (RuntimeException | LinkageError e) { p.cancel(); }
    }

    static void left(Activity a) {
        PlayerPreparation p = pending;
        if (p != null && p.host != null && p.host.get() == a) p.cancel();
    }

    static PlayerPreparation resume(Activity a) {
        PlayerPreparation p = pending;
        if (p == null) return null;
        if (!p.valid(a)) { p.cancel(); return null; }
        if (p.prime) {
            if (p.source.get() != a || !PrimeSurfaces.ignite(a) || !Playback.released()) {
                p.cancel();
                return null;
            }
        } else if (p.launch != null && MAIN.equals(a.getClass().getName())) {
            p.host = new WeakReference<>(a);
            p.ui.postDelayed(() -> p.openPlayer(a), 630);
            return null;
        } else if (!PLAYER.equals(a.getClass().getName()) || p.host == null || p.host.get() != a
                || p.waiting == null || !p.modeSet) {
            p.cancel();
            return null;
        }
        // Ownership transfers to the resumed window. Old expiry timers are harmless.
        pending = null;
        return p;
    }

    int originalPreference(int current) { return modeSet ? original : current; }

    /** Intercept only the second launch. The first call is forwarded synchronously, unchanged. */
    static boolean delay(View view, Runnable forward) {
        if (Looper.myLooper() != Looper.getMainLooper()) return false;
        playback = new WeakReference<>(view);
        PlayerPreparation p = pending;
        if (p == null || p.prime || p.launch != null || p.waiting != null || p.host == null) return false;
        Activity a = p.host.get();
        if (a == null || !p.valid(a)) return false;
        p.waiting = view;
        DisplayWait wait = new DisplayWait(SystemClock.uptimeMillis());
        boolean scheduled = p.ui.postDelayed(new Runnable() {
            @Override public void run() {
                if (a.isFinishing() || a.isDestroyed() || p.waiting != view) return;
                Display d = view.getDisplay();
                boolean active = a.hasWindowFocus() && view.isAttachedToWindow()
                        && a.getWindow().getDecorView() == view.getRootView();
                int result = wait.sample(SystemClock.uptimeMillis(), active && d != null
                        && d.isValid() && d.getMode().getModeId() == p.target.id);
                if (result == DisplayWait.WAIT && p.ui.postDelayed(this, 60)) return;
                p.waiting = null;
                if (active) {
                    // Android may decline the request. Release a rejected preference before
                    // forwarding so it cannot kick in several seconds into playback.
                    if (result == DisplayWait.TIMEOUT) {
                        WindowManager.LayoutParams params = a.getWindow().getAttributes();
                        if (params.preferredDisplayModeId == p.target.id) {
                            params.preferredDisplayModeId = p.original;
                            a.getWindow().setAttributes(params);
                        }
                    }
                    forward.run();
                } else if (!a.isFinishing() && !a.isDestroyed()) {
                    a.finish();
                }
            }
        }, 120);
        if (!scheduled) {
            p.waiting = null;
            p.cancel();
        }
        return scheduled;
    }
}
