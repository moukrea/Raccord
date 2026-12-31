package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.Display;
import android.view.WindowManager;

import dev.cadence.core.Rates;
import dev.cadence.core.SwitchGate;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/** User-started observation. No network, screenshots, accessibility service or persistent logs. */
public final class SyncService extends Service {
    private static final String TAG = "CadenceWatch";
    private static final String CHANNEL = "cadence";
    static volatile boolean running;
    static String status = tr("Stopped");
    static final PlaybackReport report = new PlaybackReport();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final SwitchGate gate = new SwitchGate(2200, 9000, 4500);
    private final SurfaceReader reader = new SurfaceReader();
    private final Runnable poll = this::poll;
    private SharedPreferences prefs;
    private ModeOverlay overlay;
    private boolean alive;
    private int active = -1;
    private int failures;
    private long verify;
    private long lastKnown;
    private double selected;
    private boolean automatic, measured, inPreview, precise, measurementOnly;

    static boolean canObserve(Context c) {
        return c.checkSelfPermission("android.permission.DUMP") == PackageManager.PERMISSION_GRANTED;
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        if (Updates.enabled(this)) Updates.initialize(this);
        prefs = getSharedPreferences("cadence", MODE_PRIVATE);
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, tr("Video playback"), NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, Dashboard.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification note = new Notification.Builder(this, CHANNEL)
                .setContentTitle("Raccord")
                .setContentText(tr("Watching for playback · Open to stop"))
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentIntent(open).setOngoing(true).build();
        startForeground(23, note);
        Context windowContext = this;
        if (Build.VERSION.SDK_INT >= 30) {
            Display display = getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
            windowContext = createDisplayContext(display).createWindowContext(
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        }
        overlay = new ModeOverlay(windowContext);
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (!prefs.getBoolean("enabled", false) || !canObserve(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        automatic = prefs.getBoolean("automatic", false);
        report.reset();
        if (automatic && !Settings.canDrawOverlays(this)) {
            lostPermission();
            return START_NOT_STICKY;
        }
        if (!alive) {
            running = alive = true;
            status = tr("Looking for playback…");
            ui.post(poll);
        } else release();
        return START_STICKY;
    }

    private void lostPermission() {
        release();
        report.error(() -> tr("Overlay permission unavailable. You can still use observation."));
        prefs.edit().putBoolean("enabled", false).apply();
        stopSelf();
    }

    private void poll() {
        if (!alive) return;
        if (automatic && !Settings.canDrawOverlays(this)) {
            lostPermission();
            return;
        }
        if (!canObserve(this) || !prefs.getBoolean("enabled", false)) {
            stopSelf();
            return;
        }
        if (!getSystemService(PowerManager.class).isInteractive()) {
            release();
            status = tr("Display asleep");
            ui.postDelayed(poll, 4500);
            return;
        }
        worker.submit(() -> {
            try {
                SurfaceReader.Result r = reader.read(prefs, getSystemService(android.media.AudioManager.class));
                ui.post(() -> update(r));
            } catch (IOException | RuntimeException e) {
                // Include stage and type only. Never log window titles, layer names or raw dumps.
                String detail = e instanceof SurfaceDump.Failure ? e.getMessage()
                        : e.getClass().getSimpleName() + " at " + e.getStackTrace()[0];
                Log.w(TAG, "Reading display state failed (" + detail + ")");
                ui.post(() -> update(null));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

    private void update(SurfaceReader.Result r) {
        if (!alive) return;
        try {
            if (r == null) {
                if (++failures >= 3) {
                    report.error(() -> tr("Display diagnostics unavailable or timed out."));
                    Log.w(TAG, "Diagnostics unavailable");
                    prefs.edit().putBoolean("enabled", false).apply();
                    stopSelf();
                    return;
                }
            } else {
                failures = 0;
                observe(r);
            }
            ui.postDelayed(poll, r == null || r.app < 0 ? 2400 : 800);
        } catch (RuntimeException e) {
            release();
            report.error(() -> tr("Android refused the display mode request."));
            prefs.edit().putBoolean("enabled", false).apply();
            Log.w(TAG, "Mode request unavailable (" + e.getClass().getSimpleName() + ")");
            stopSelf();
        }
    }

    private void observe(SurfaceReader.Result r) {
        if (r.app != active || r.measurementOnly != measurementOnly) {
            release();
            active = r.app;
            measurementOnly = r.measurementOnly;
            if (active >= 0) Log.i(TAG, "Surface " + Targets.NAMES[active]);
        }
        if (r.app < 0) {
            status = tr("Waiting for a video");
            return;
        }
        long now = SystemClock.uptimeMillis();
        String app = Targets.NAMES[active];
        if (r.preview) {
            if (!inPreview) {
                release();
                active = r.app;
                inPreview = true;
                Log.i(TAG, app + " small preview " + (float) r.fps + " fps ignored");
            }
            status = app + tr(" · menu preview");
            report.preview(app, r.fps);
            return;
        }
        inPreview = false;
        status = app + (r.fps == 0 ? tr(" · measuring") : " · " + Dashboard.hz(r.fps) + tr(" fps"));
        if (r.fps != 0) lastKnown = now;
        // HDMI resync can temporarily remove timing data, or saturate the new mode.
        boolean grace = r.moving && selected != 0 && (now - lastKnown < 20000
                || (overlay.owns() && Rates.matches(overlay.actual().hz, selected)));
        double fps = gate.update(now, grace && r.fps == 0 ? selected : r.fps, r.stableMs);
        if (fps != selected) {
            selected = fps;
            if (fps == 0) {
                overlay.clear();
                verify = 0;
                Log.i(TAG, "Released mode");
            } else {
                measured = true;
                precise = r.precise;
                // SurfaceFlinger reports frames after playback has started. A non-seamless
                // change at this point can close the Prime Video or Disney+ player.
                Supplier<String> decision = automatic && measurementOnly
                        ? () -> tr("Cannot distinguish a preview. Use the Prime Video copy to match the display.")
                        : overlay.request(fps, automatic && Settings.canDrawOverlays(this), active == 0 || active == 2);
                report.playback(app, fps, r.precise, decision);
                Log.i(TAG, app + " " + (float) fps + " fps " + (r.precise ? "desired" : "estimated") + " — " + decision.get());
                verify = overlay.owns() ? now + 5500 : 0;
            }
        } else if (!precise && selected != 0 && r.precise && r.fps == selected) {
            // A stable estimate can precede the same rate from presentation timestamps.
            precise = true;
            report.confirmTimestamps();
            Log.i(TAG, app + " " + (float) selected + " fps desired — timestamps confirmed");
        } else if (!measured && selected == 0 && r.fps == 0) {
            report.unresolved(app, r.count != 0);
        }
        if (verify != 0 && now >= verify) {
            verify = 0;
            Rates.Mode mode = overlay.actual();
            boolean ok = Rates.matches(mode.hz, selected);
            if (!ok) overlay.clear();
            Supplier<String> outcome = () -> (ok ? tr("Mode confirmed") : tr("Request ignored, display stayed"))
                    + tr(" at ") + RateText.hz(mode.hz) + " Hz";
            report.playback(app, selected, precise, outcome);
            Log.i(TAG, outcome.get());
        }
    }

    private void release() {
        if (overlay != null) overlay.clear();
        if (selected != 0) Log.i(TAG, "Released mode");
        gate.reset();
        selected = 0;
        active = -1;
        verify = lastKnown = 0;
        measured = inPreview = precise = measurementOnly = false;
    }

    @Override public void onDestroy() {
        alive = running = false;
        ui.removeCallbacksAndMessages(null);
        worker.shutdownNow();
        release();
        status = tr("Stopped");
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
