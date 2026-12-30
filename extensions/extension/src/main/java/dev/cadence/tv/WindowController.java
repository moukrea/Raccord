package dev.cadence.tv;

import android.app.Activity;
import android.app.Application;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Display;
import android.view.Surface;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;

import java.lang.ref.WeakReference;

import dev.cadence.android.DisplayModes;
import dev.cadence.core.Rates;
import dev.cadence.core.Rates.Mode;
import dev.cadence.core.SwitchGate;

/** All display requests and restorations run on the foreground Activity's UI thread. */
final class WindowController implements Application.ActivityLifecycleCallbacks, Runnable {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final SwitchGate gate = new SwitchGate(2750, 8000, 4500);
    private WeakReference<Activity> current = new WeakReference<>(null);
    private Mode baseline;
    private double applied;
    private int original, owned;
    private boolean playerOverride;
    private long checkAt, emptySince;
    private long generation;
    private PrimeCatalogue catalogue;
    private boolean automatic;

    @Override public void onActivityResumed(Activity activity) {
        try {
            if (activity == current.get()) return;
            leave();
            current = new WeakReference<>(activity);
            long stamp = generation;
            android.content.Context context = activity.getApplicationContext();
            LocalOptions.READER.execute(() -> {
                LocalOptions flags = LocalOptions.read(context);
                ui.post(() -> applyOptions(stamp, flags));
            });
        } catch (RuntimeException | LinkageError e) { disable(e); }
    }

    private void applyOptions(long stamp, LocalOptions options) {
        Activity a = current.get();
        if (stamp != generation || a == null || a.isDestroyed() || a.isFinishing()) return;
        automatic = options.automatic;
        if (options.catalogue) {
            try {
                catalogue = new PrimeCatalogue(a);
                catalogue.start();
            } catch (RuntimeException | LinkageError | OutOfMemoryError problem) {
                if (catalogue != null) catalogue.close();
                catalogue = null;
                Log.w(Playback.TAG, "Catalogue unavailable");
            }
        }
        if (automatic) ui.post(this);
    }

    @Override public void onActivityPaused(Activity a) { if (a == current.get()) leave(); }
    @Override public void onActivityStopped(Activity a) { if (a == current.get()) leave(); }
    @Override public void onActivityDestroyed(Activity a) { if (a == current.get()) leave(); }
    @Override public void onActivityCreated(Activity a, Bundle b) {}
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}

    private void leave() {
        generation++;
        if (catalogue != null) {
            catalogue.close();
            catalogue = null;
        }
        ui.removeCallbacks(this);
        Activity a = current.get();
        current.clear();
        try {
            if (a != null) restore(a.getWindow());
        } catch (RuntimeException | LinkageError e) {
            Log.w(Playback.TAG, "Window already gone");
        }
        owned = 0;
        baseline = null;
        applied = 0;
        checkAt = emptySince = 0;
        playerOverride = false;
        gate.reset();
    }

    private void disable(Throwable error) {
        Log.w(Playback.TAG, "Skipping window (" + error.getClass().getSimpleName() + ")");
        leave();
    }

    private void restore(Window w) {
        if (owned != 0 && w != null) {
            WindowManager.LayoutParams p = w.getAttributes();
            if (p.preferredDisplayModeId == owned) {
                p.preferredDisplayModeId = original;
                w.setAttributes(p);
                Log.i(Playback.TAG, "Restored window preference #" + original);
            }
        }
        owned = 0;
        checkAt = 0;
        baseline = null;
    }

    @Override public void run() {
        Activity a = current.get();
        if (a == null || a.isDestroyed() || a.isFinishing()) {
            leave();
            return;
        }
        try {
            tick(a);
            if (automatic) ui.postDelayed(this, 500);
        } catch (RuntimeException | LinkageError e) { disable(e); }
    }

    private void tick(Activity a) {
        Window w = a.getWindow();
        Display d = a.getWindowManager().getDefaultDisplay();
        if (w == null || d == null || !d.isValid() || d.getState() == Display.STATE_OFF
                || a.isInPictureInPictureMode() || a.isInMultiWindowMode()) {
            restore(w);
            gate.reset();
            applied = 0;
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (owned != 0 && w.getAttributes().preferredDisplayModeId != owned) {
            // The player has made a newer choice. Do not fight it or overwrite it on stop.
            owned = 0;
            checkAt = 0;
            baseline = null;
            playerOverride = true;
            Log.i(Playback.TAG, "Player took control of the display mode");
        }
        if (checkAt > 0 && now >= checkAt) {
            Mode actual = DisplayModes.of(d.getMode());
            Log.i(Playback.TAG, "Reported " + actual + " compatible=" + Rates.matches(actual.hz, applied));
            checkAt = 0; // A rejected request must not cause repeated HDMI resync attempts.
        }
        if (Playback.paused(now)) return;
        // Avoid polling the audio service for normal codec paths and while browsing.
        AudioManager audio = Playback.needsAudio() ? a.getSystemService(AudioManager.class) : null;
        Playback.Sample sample = Playback.sample(now, audio != null && audio.isMusicActive());
        if (sample != null) {
            View root = w.getDecorView();
            String pkg = a.getApplicationInfo().packageName;
            boolean prime = "dev.cadence.alt.prime".equals(pkg) || "com.amazon.amazonvideo.livingroom".equals(pkg);
            if (smallPreview(root, sample.surface) || (prime && PrimeSurfaces.previewPage(root))) sample = null;
        }
        if (sample == null && Playback.empty()) {
            if (emptySince == 0) emptySince = now;
            if (now - emptySince >= 1500) gate.reset();
        } else emptySince = 0;
        double fps = gate.update(now, sample == null ? 0 : sample.fps);
        if (fps == 0) playerOverride = false;
        if (playerOverride || fps == applied) return;
        if (fps == 0) {
            restore(w);
            if (applied != 0) Log.i(Playback.TAG, "Playback idle");
            applied = 0;
            return;
        }
        if (!a.hasWindowFocus() || sample == null) return;
        applied = fps;
        Mode actual = DisplayModes.of(d.getMode());
        if (baseline == null) {
            baseline = actual;
            original = w.getAttributes().preferredDisplayModeId;
        }
        Mode next = DisplayModes.choose(d, baseline, fps);
        Log.i(Playback.TAG, "Source " + (float) fps + " fps (" + sample.source + "), display "
                + actual + ", target " + (next == null ? "unavailable" : next));
        if (next == null || next.id == baseline.id
                || actual.width != baseline.width || actual.height != baseline.height) {
            restore(w);
            return;
        }
        if (Rates.matches(actual.hz, fps) || owned == next.id) return;
        WindowManager.LayoutParams p = w.getAttributes();
        if (owned == 0) original = p.preferredDisplayModeId;
        p.preferredDisplayModeId = next.id;
        owned = next.id;
        checkAt = now + 5000;
        w.setAttributes(p);
        Log.i(Playback.TAG, "Requested mode #" + owned);
    }

    // Reject a known small or hidden SurfaceView. Some players render into other surface types.
    private static boolean smallPreview(View v, Surface target) {
        if (v instanceof SurfaceView && ((SurfaceView) v).getHolder().getSurface() == target) {
            View root = v.getRootView();
            return !v.isShown() || v.getWidth() < root.getWidth() * .65f
                    || v.getHeight() < root.getHeight() * .5f;
        }
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (smallPreview(group.getChildAt(i), target)) return true;
            }
        }
        return false;
    }
}
