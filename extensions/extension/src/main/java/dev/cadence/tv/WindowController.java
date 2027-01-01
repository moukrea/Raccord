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
import android.view.KeyEvent;
import android.view.Surface;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;

import java.lang.ref.WeakReference;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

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
    private volatile long generation;
    private PrimeCatalogue catalogue;
    private boolean automatic;
    private boolean prime, disney;
    private long programme;
    private PlayerPreparation prepared;
    private InputWatch watch;
    private boolean interrupted;
    private long holdUntil;

    private void userInput(int code) {
        Activity a = current.get();
        if (a == null) return;
        if (prepared != null) prepared.press = null;
        PlayerPreparation.input(a);
        if (PlayerPreparation.PLAYER.equals(a.getClass().getName())) interrupted = true;
        boolean select = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                || code == KeyEvent.KEYCODE_NUMPAD_ENTER || code == KeyEvent.KEYCODE_BUTTON_A
                || code == KeyEvent.KEYCODE_MEDIA_PLAY || code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
        if (prime) Playback.input(select);
        if (holdUntil != 0 && Playback.menuSession() && !select) finishProgramme(a.getWindow());
    }

    private void finishProgramme(Window w) {
        restore(w);
        programme = holdUntil = emptySince = 0;
        prepared = null;
        applied = 0;
        playerOverride = false;
        Log.i(Playback.TAG, "Playback idle");
    }

    private void takeOver(Activity a) {
        prepared = PlayerPreparation.resume(a);
        if (prepared == null) return;
        Window w = a.getWindow();
        WindowManager.LayoutParams p = w.getAttributes();
        original = prepared.originalPreference(p.preferredDisplayModeId);
        owned = prepared.target.id;
        applied = prepared.fps;
        if (p.preferredDisplayModeId != owned) {
            p.preferredDisplayModeId = owned;
            w.setAttributes(p);
        }
        checkAt = SystemClock.uptimeMillis() + DisplayWait.LIMIT_MS;
        Log.i(Playback.TAG, "Preparing mode #" + owned);
        if (prepared.prime) holdUntil = SystemClock.uptimeMillis() + 32000;
    }

    private boolean waitingForPrime(Activity a, long stamp) {
        return stamp == generation && prime && holdUntil != 0 && automatic && prepared != null
                && !a.isFinishing() && !a.isDestroyed() && Playback.menuSession();
    }

    private boolean onTarget(Activity a) {
        Display d = a.getWindowManager().getDefaultDisplay();
        return !playerOverride && owned != 0 && owned == prepared.target.id && a.hasWindowFocus()
                && !a.isInPictureInPictureMode() && !a.isInMultiWindowMode()
                && a.getWindow().getAttributes().preferredDisplayModeId == owned
                && d != null && d.isValid() && d.getState() == Display.STATE_ON && d.getMode().getModeId() == owned;
    }

    private void prompt(Activity a, long stamp) {
        if (!waitingForPrime(a, stamp) || !a.hasWindowFocus()) return;
        boolean fr = "fr".equals(java.util.Locale.getDefault().getLanguage());
        String prefix = onTarget(a) ? String.format(java.util.Locale.getDefault(), "%.3f Hz  ·  ", prepared.target.hz)
                : fr ? "Fréquence inchangée  ·  " : "Display unchanged  ·  ";
        String instruction = fr ? "Si le titre est inclus, choisis Lecture ou Reprendre"
                : "If the title is included, choose Play or Resume";
        android.widget.Toast.makeText(a, prefix + instruction, android.widget.Toast.LENGTH_LONG).show();
    }

    private void resumePrime(Activity a, long stamp, int code) {
        if (!waitingForPrime(a, stamp)) return;
        prepared.press = null;
        try {
            if (code > 0 && onTarget(a) && catalogue != null && catalogue.repeat(code)) {
                Log.i(Playback.TAG, "Matched included Prime button, sent one selection");
                // A host can ignore the second press. Never send another.
                ui.postDelayed(() -> prompt(a, stamp), 2500);
                return;
            }
        } catch (RuntimeException | LinkageError ignored) {}
        prompt(a, stamp);
    }

    private void continuePrime(Activity a, boolean autoResume) {
        long stamp = generation;
        DisplayWait wait = new DisplayWait(SystemClock.uptimeMillis());
        ui.postDelayed(new Runnable() {
            @Override public void run() {
                if (!waitingForPrime(a, stamp)) return;
                int result = wait.sample(SystemClock.uptimeMillis(), onTarget(a));
                if (result == DisplayWait.WAIT) {
                    ui.postDelayed(this, 80);
                    return;
                }
                if (result != DisplayWait.READY) {
                    // Withdrawing a rejected request must not turn a retry into a new probe.
                    restore(a.getWindow());
                } else if (autoResume && catalogue != null && prepared.press != null) {
                    PrimeResume.Press press = prepared.press;
                    prepared.press = null;
                    catalogue.verify(press, code -> resumePrime(a, stamp, code));
                    return;
                }
                prepared.press = null;
                prompt(a, stamp);
            }
        }, 330);
    }

    @Override public void onActivityResumed(Activity activity) {
        try {
            if (activity instanceof PrepareScreen || activity == current.get()) return;
            leave();
            current = new WeakReference<>(activity);
            takeOver(activity);
            if (PlayerPreparation.returning(activity) || PrimeSurfaces.ignite(activity)
                    || PlayerPreparation.PLAYER.equals(activity.getClass().getName())) {
                watch = new InputWatch(activity.getWindow(), this::userInput);
            }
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
        prime = PrimeSurfaces.ignite(a);
        String pkg = a.getApplicationInfo().packageName;
        String name = a.getClass().getName();
        disney = ("dev.cadence.alt.disney".equals(pkg) || "com.disney.disneyplus".equals(pkg))
                && PlayerPreparation.PLAYER.equals(name);
        // Never allow the general, late timestamp path for browsing activities.
        if (!prime && !disney && (name.startsWith("com.bamtechmedia.") || name.startsWith("com.disney.")
                || name.startsWith("com.amazon."))) automatic = false;
        // The catalogue also uses player state to stay out of playback with matching off.
        if (prime || disney) Playback.listen(this, disney);
        if (prepared != null && !automatic) finishProgramme(a.getWindow());
        if (prime && (options.tabs.enabled() || options.resume)) {
            try {
                catalogue = new PrimeCatalogue(a, options.tabs, options.resume);
                catalogue.start();
            } catch (RuntimeException | LinkageError | OutOfMemoryError problem) {
                if (catalogue != null) catalogue.close();
                catalogue = null;
                Log.w(Playback.TAG, "Catalogue unavailable");
            }
        }
        if (prepared != null && prepared.prime) continuePrime(a, options.resume);
        if (automatic) ui.post(this);
    }

    @Override public void onActivityPaused(Activity a) {
        PlayerPreparation.left(a);
        if (a == current.get()) leave();
    }
    @Override public void onActivityStopped(Activity a) { if (a == current.get()) leave(); }
    @Override public void onActivityDestroyed(Activity a) { if (a == current.get()) leave(); }
    @Override public void onActivityCreated(Activity a, Bundle b) { PlayerPreparation.created(a); }
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}

    private void leave() {
        generation++;
        interrupted = false;
        if (prime || disney) Playback.listen(null, false);
        prime = disney = automatic = false;
        programme = 0;
        if (catalogue != null) {
            catalogue.close();
            catalogue = null;
        }
        if (watch != null) { watch.close(); watch = null; }
        if (prepared != null) { prepared.abandon(); prepared = null; }
        ui.removeCallbacks(this);
        Activity a = current.get();
        current.clear();
        try {
            if (a != null) restore(a.getWindow());
        } catch (RuntimeException | LinkageError e) {
            Log.w(Playback.TAG, "Window already gone");
        }
        owned = 0;
        holdUntil = 0;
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
        if (prime || disney) {
            // Bind a retry to buffering even when the host never sends a second format.
            if (prime && prepared != null && holdUntil != 0) {
                programme = Playback.currentProgramme();
                if (programme != 0) holdUntil = 0;
                else if (now >= holdUntil) finishProgramme(w);
            }
            // Ignore rebuffering and short advertisement-to-programme transitions.
            if (programme == 0 || Playback.programme(programme)) emptySince = 0;
            else if (!Playback.menuSession()) {
                programme = Playback.currentProgramme();
                emptySince = 0;
            } else if (emptySince == 0) emptySince = now;
            else if (now - emptySince >= 850) finishProgramme(w);
            return;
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
        request(w, d, now, fps, sample.source);
    }

    private void request(Window w, Display d, long now, double fps, String source) {
        applied = fps;
        Mode actual = DisplayModes.of(d.getMode());
        if (baseline == null) {
            baseline = actual;
            original = w.getAttributes().preferredDisplayModeId;
        }
        Mode next = DisplayModes.choose(d, baseline, fps);
        Log.i(Playback.TAG, "Source " + (float) fps + " fps (" + source + "), display "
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

    // Prime needs its metadata callback to return before it can resize the trailer
    // surface. A BUFFERING callback may also hold the session monitor.
    void bufferedRate(long token, double rate) {
        ui.post(() -> beforeDecoder(token, null, rate));
    }

    /** A bounded wait gives a newly created player surface time to occupy the screen.
     * Do not block the main looper or a MediaSession lock. Never switch from a late format. */
    void beforeDecoder(long token, Surface target, double fps) {
        boolean main = Looper.myLooper() == Looper.getMainLooper();
        CountDownLatch ready = new CountDownLatch(1);
        long start = SystemClock.uptimeMillis();
        Runnable task = new Runnable() {
            @Override public void run() {
                boolean wait = false;
                try {
                    Activity a = current.get();
                    if ((!prime && !disney) || !automatic || a == null || a.isFinishing() || a.isDestroyed()
                            || a.isInPictureInPictureMode() || a.isInMultiWindowMode() || interrupted
                            || playerOverride || programme != 0 || !Playback.starting(token)) return;
                    Window w = a.getWindow();
                    Display d = a.getWindowManager().getDefaultDisplay();
                    if (w == null || d == null || !d.isValid() || d.getState() != Display.STATE_ON) return;
                    View root = w.getDecorView();
                    if (!a.hasWindowFocus() || !(disney ? PrimeSurfaces.disney(root, root, target)
                            : PrimeSurfaces.fullscreen(root, target))) {
                        if (SystemClock.uptimeMillis() - start < 392) wait = ui.postDelayed(this, 24);
                        return;
                    }
                    if (!Playback.starting(token)) return;
                    programme = token;
                    if (prepared != null) { holdUntil = 0; return; }
                    Mode base = DisplayModes.of(d.getMode());
                    Mode next = DisplayModes.choose(d, base, fps);
                    if (next != null && next.id != base.id && !Rates.matches(base.hz, fps)) {
                        PlayerPreparation.start(a, next, fps, prime,
                                prime && catalogue != null ? catalogue.takePress() : null);
                    }
                } catch (RuntimeException | LinkageError e) {
                    Log.w(Playback.TAG, "Early display request unavailable");
                } finally { if (!wait) ready.countDown(); }
            }
        };
        if (main) {
            task.run();
            return;
        }
        if (!ui.post(task)) return;
        try {
            ready.await(470, TimeUnit.MILLISECONDS);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } finally {
            ui.removeCallbacks(task);
        }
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
