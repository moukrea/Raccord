package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import dev.cadence.copy.CopyBuilder;
import dev.cadence.copy.PlayerApp;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One build at a time. Never holds an Activity. Results can survive a TV settings round-trip. */
final class CopyWork {
    enum Stage { IDLE, PREPARE, READY, WRITE, WAIT, DONE, ERROR }
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService WORKERS = Executors.newSingleThreadExecutor();
    private static final String SESSION = "session", OWNER = "sessionApp";
    private static final long TTL = 30 * 60 * 1000L;
    private static boolean initialized;
    private static Context context;
    private static File folder;
    private static CopyBuilder.Result result;
    private static PlayerState before;
    private static volatile Thread worker;
    private static volatile boolean cancel;
    private static Intent confirmation;
    private static long started;
    static PlayerApp app;
    static Stage stage = Stage.IDLE;
    static String message = "";
    private static volatile String progress = "";

    private CopyWork() {}

    private static SharedPreferences prefs() {
        return context.getSharedPreferences("copy", Context.MODE_PRIVATE);
    }

    private static SharedPreferences cache() {
        return context.getSharedPreferences("copyReady", Context.MODE_PRIVATE);
    }

    static void goingToSettings() {
        cache().edit().putBoolean("resumeCopy", true).commit();
    }

    static boolean returningFromSettings() {
        if (stage != Stage.READY || !cache().getBoolean("resumeCopy", false)) return false;
        cache().edit().remove("resumeCopy").apply();
        return true;
    }

    private static void remember(PlayerState state, CopyBuilder.Result ready) throws IOException {
        boolean saved = cache().edit().clear()
                .putInt("patchRevision", CopyBuilder.PATCH_REVISION)
                .putString("patchSet", state.patchSet)
                .putString(OWNER, state.app.original)
                .putString("signer", ready.signer)
                .putLong("expires", System.currentTimeMillis() + TTL)
                .putLong("original", ready.version)
                .putLong("installed", state.copyVersion)
                .putLong("updated", state.source.lastUpdateTime)
                .putInt("parts", ready.files.size())
                .putInt("hooks", ready.hooks).commit();
        if (!saved) throw new IOException(tr("Could not save the prepared copy."));
    }

    private static void prepared(CopyBuilder.Result built, long remaining) {
        stage = Stage.READY;
        result = built;
        message = tr("Copy signed · ") + built.files.size() + " APK · " + built.hooks + tr(" video calls");
        MAIN.postDelayed(expire, remaining);
    }

    private static boolean recover() {
        SharedPreferences p = cache();
        long remaining = p.getLong("expires", 0) - System.currentTimeMillis();
        if (remaining <= 0 || remaining > TTL || p.getInt("patchRevision", 0) != CopyBuilder.PATCH_REVISION) return false;
        try {
            PlayerApp player = PlayerApp.original(p.getString(OWNER, ""));
            PlayerState state = new PlayerState(context, player);
            if (!state.available() || !state.key.equals(p.getString("signer", "")) ||
                    !state.patchSet.equals(p.getString("patchSet", "")) ||
                    state.officialVersion != p.getLong("original", -1) ||
                    state.copyVersion != p.getLong("installed", -2) ||
                    state.source.lastUpdateTime != p.getLong("updated", -1)) return false;
            CopyBuilder.Result ready = CopyBuilder.recover(folder, p.getInt("parts", 0),
                    state.officialVersion, p.getInt("hooks", 0), state.key);
            if (ready.files.size() != state.inputs().size()) return false;
            app = player;
            before = state;
            prepared(ready, remaining);
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    static void initialize(Context c) {
        if (initialized) return;
        initialized = true;
        context = c.getApplicationContext();
        folder = new File(context.getCacheDir(), "assemblage");
        int session = prefs().getInt(SESSION, -1);
        if (session < 0 && recover()) return;
        cache().edit().clear().apply();
        WORKERS.execute(CopyWork::clean);
        String id = prefs().getString(OWNER, "");
        for (PlayerApp p : PlayerApp.values()) {
            if (session < 0 || !p.original.equals(id)) continue;
            app = p;
            PackageInstaller pi = context.getPackageManager().getPackageInstaller();
            if (pi.getSessionInfo(session) != null) {
                stage = Stage.WAIT;
                message = tr("Waiting for installation. If the prompt closed, cancel and try again.");
            } else {
                clearSession();
            }
        }
    }

    private static void clean() {
        File[] files = folder.listFiles();
        if (files != null) {
            for (File file : files) {
                if (file.isFile() && !file.delete()) Log.w("CadenceCopy", "Temporary file not removed");
            }
        }
    }

    static boolean busy() {
        return stage == Stage.PREPARE || stage == Stage.WRITE || stage == Stage.WAIT;
    }

    static String description() {
        if (stage == Stage.PREPARE || stage == Stage.WRITE) {
            long s = Math.max(0, (SystemClock.elapsedRealtime() - started) / 1000);
            return (cancel ? tr("Cancelling…") : progress) + "   ·   " + s + " s";
        }
        return message;
    }

    private static byte[] asset(String name) throws IOException {
        try (InputStream input = context.getAssets().open(name); ByteArrayOutputStream data = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            for (int n; (n = input.read(buf)) >= 0;) data.write(buf, 0, n);
            return data.toByteArray();
        }
    }

    private static void error(Throwable e) {
        cache().edit().clear().apply();
        boolean stopped = cancel || e instanceof InterruptedIOException;
        if (!stopped) Log.w("CadenceCopy", "Copy failed at " + progress, e);
        final String reason;
        if (stopped) reason = tr("Preparation cancelled.");
        else if (e instanceof OutOfMemoryError) reason = tr("Not enough memory. Try the ADB setup.");
        else if (e instanceof IOException && e.getMessage() != null && !e.getMessage().contains("/")) {
            reason = e.getMessage();
        } else if (e instanceof java.security.GeneralSecurityException) reason = tr("Local signing is unavailable on this TV.");
        else reason = progress + tr(" · failed (") + e.getClass().getSimpleName() + tr("). Try the ADB setup.");
        clean();
        MAIN.post(() -> {
            stage = stopped ? Stage.IDLE : Stage.ERROR;
            message = reason;
            result = null;
            cancel = false;
        });
    }

    static void prepare(Context c, PlayerState state) {
        initialize(c);
        if (busy() || !state.available()) return;
        MAIN.removeCallbacks(expire);
        cache().edit().clear().apply();
        app = state.app;
        before = state;
        message = "";
        progress = tr("Preparing the local key");
        started = SystemClock.elapsedRealtime();
        stage = Stage.PREPARE;
        cancel = false;
        result = null;
        WORKERS.execute(() -> {
            worker = Thread.currentThread();
            try {
                clean();
                if (cancel) throw new InterruptedIOException();
                SigningKeys keys = new SigningKeys(state.app);
                CopyBuilder.ExtraPatches extras = new PatchStore(context, state.app).selected(state);
                if (!state.patchSet.equals(extras == null ? "" : extras.identity())) {
                    throw new IOException(tr("Source changed. Try again."));
                }
                CopyBuilder.Result built = CopyBuilder.build(state.app, state.inputs(), folder,
                        new TvBanner(asset("tiles/tile-mask.png"),
                                asset("tiles/" + state.app.name() + ".png")), asset("cadence.mpe"),
                        keys.key, keys.cert, text -> progress = text, extras);
                if (built.version != state.officialVersion) throw new IOException(tr("Unexpected source version."));
                state.checkAgain(context, built.signer);
                if (cancel) throw new InterruptedIOException();
                remember(state, built);
                MAIN.post(() -> {
                    if (cancel) {
                        reset(tr("Preparation cancelled."));
                        return;
                    }
                    prepared(built, TTL);
                });
            } catch (Exception | LinkageError | OutOfMemoryError e) {
                error(e);
            } finally {
                worker = null;
            }
        });
    }

    private static final Runnable expire = () -> {
        if (stage == Stage.READY) reset(tr("The prepared copy expired. Try again."));
    };

    private static void reset(String text) {
        cache().edit().clear().apply();
        MAIN.removeCallbacks(expire);
        result = null;
        cancel = false;
        message = text;
        stage = Stage.IDLE;
        WORKERS.execute(CopyWork::clean);
    }

    static void stop() {
        if (stage == Stage.WRITE) return;
        if (stage == Stage.PREPARE) {
            cancel = true;
            Thread t = worker;
            if (t != null) t.interrupt();
            return;
        }
        if (stage == Stage.WAIT) {
            int id = prefs().getInt(SESSION, -1);
            if (id >= 0) {
                try { context.getPackageManager().getPackageInstaller().abandonSession(id); }
                catch (RuntimeException ignored) { return; }
            }
            clearSession();
        }
        reset(tr("Preparation cancelled."));
    }

    static void install() {
        if (stage != Stage.READY || result == null || !context.getPackageManager().canRequestPackageInstalls()) return;
        MAIN.removeCallbacks(expire);
        stage = Stage.WRITE;
        progress = tr("Checking the copy");
        started = SystemClock.elapsedRealtime();
        final CopyBuilder.Result ready = result;
        final PlayerState origin = before;
        WORKERS.execute(() -> {
            int id = -1;
            PackageInstaller installer = context.getPackageManager().getPackageInstaller();
            try {
                origin.checkAgain(context, ready.signer);
                CopyBuilder.verifyReady(origin.app, ready);
                progress = tr("Sending the copy to the installer");
                PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                        PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(origin.app.copy);
                if (Build.VERSION.SDK_INT >= 31) {
                    params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
                }
                long size = 0;
                for (File file : ready.files) size += file.length();
                params.setSize(size);
                id = installer.createSession(params);
                try (PackageInstaller.Session session = installer.openSession(id)) {
                    byte[] buffer = new byte[65536];
                    for (File file : ready.files) {
                        try (InputStream source = new FileInputStream(file);
                             OutputStream out = session.openWrite(file.getName(), 0, file.length())) {
                            for (int n; (n = source.read(buffer)) != -1;) out.write(buffer, 0, n);
                            session.fsync(out);
                        }
                    }
                    origin.checkAgain(context, ready.signer);
                    if (!prefs().edit().putInt(SESSION, id).putString(OWNER, origin.app.original).commit()) {
                        throw new IOException(tr("Could not save the installation session."));
                    }
                    Intent response = new Intent(context, InstallResult.class)
                            .setAction(context.getPackageName() + ".INSTALL." + id);
                    PendingIntent callback = PendingIntent.getBroadcast(context, id, response,
                            PendingIntent.FLAG_UPDATE_CURRENT |
                            (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0));
                    session.commit(callback.getIntentSender());
                }
                cache().edit().clear().apply();
                MAIN.post(() -> {
                    if (stage != Stage.WRITE) return;
                    stage = Stage.WAIT;
                    message = tr("Waiting for Android confirmation…");
                });
                clean();
            } catch (Exception | LinkageError | OutOfMemoryError e) {
                if (id >= 0) {
                    try { installer.abandonSession(id); } catch (RuntimeException ignored) {}
                }
                clearSession();
                error(e);
            }
        });
    }

    private static void clearSession() {
        prefs().edit().remove(SESSION).remove(OWNER).apply();
        confirmation = null;
    }

    /** Called only by the explicit, non-exported installer result receiver. */
    static void received(Context c, Intent i) {
        initialize(c);
        int id = prefs().getInt(SESSION, -1);
        if (id < 0 || app == null || i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) != id ||
                !(context.getPackageName() + ".INSTALL." + id).equals(i.getAction())) return;
        int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            confirmation = i.getParcelableExtra(Intent.EXTRA_INTENT);
            stage = Stage.WAIT;
            message = tr("Confirm the installation in Android.");
            return;
        }
        clearSession();
        result = null;
        stage = Stage.ERROR;
        switch (status) {
            case PackageInstaller.STATUS_SUCCESS:
                stage = Stage.DONE;
                message = tr("Copy installed. Open the player with the Raccord banner.");
                break;
            case PackageInstaller.STATUS_FAILURE_ABORTED:
                message = tr("Installation cancelled in Android.");
                break;
            case PackageInstaller.STATUS_FAILURE_BLOCKED:
                message = tr("Android blocked installation. Check your permissions.");
                break;
            case PackageInstaller.STATUS_FAILURE_STORAGE:
                message = tr("Android needs more space for this copy.");
                break;
            case PackageInstaller.STATUS_FAILURE_CONFLICT:
                message = tr("Another installation uses this identity. The original is unchanged.");
                break;
            default:
                message = tr("Android refused installation (code ") + status + ").";
        }
        Updates.checkLater(c);
    }

    static Intent takeConfirmation() {
        Intent pending = confirmation;
        confirmation = null;
        return pending;
    }
}
