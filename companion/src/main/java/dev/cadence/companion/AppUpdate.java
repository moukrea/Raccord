package dev.cadence.companion;


import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import com.android.apksig.ApkVerifier;
import dev.cadence.copy.PlayerApp;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Checks are independent of copy notifications. Installation always starts from the TV remote. */
public final class AppUpdate extends JobService {
    enum State { IDLE, CHECKING, CURRENT, AVAILABLE, OFFLINE, DOWNLOADING, CONFIRM, CANCELLED, ERROR }
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private static final int JOB = 7320;
    private static final String SESSION = "pendingUpdate";
    private static final String ACTION = "dev.cadence.companion.SELF.";
    private static ReleaseInfo candidate;
    private static PackageInfo installed;
    private static boolean loaded;
    private static Intent confirmation;
    private static long waitingSince;
    static State state = State.IDLE;
    private JobParameters current;

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("raccordUpdates", MODE_PRIVATE);
    }

    static boolean enabled(Context c) {
        return prefs(c).getBoolean("automatic", true);
    }

    static void enable(Context c, boolean on) {
        prefs(c).edit().putBoolean("automatic", on).apply();
        schedule(c);
        if (on) check(c, true);
    }

    static void schedule(Context c) {
        JobScheduler scheduler = c.getSystemService(JobScheduler.class);
        try {
            if (!enabled(c)) scheduler.cancel(JOB);
            else if (scheduler.getPendingJob(JOB) == null) {
                scheduler.schedule(new JobInfo.Builder(JOB, new ComponentName(c, AppUpdate.class))
                        .setPeriodic(TimeUnit.HOURS.toMillis(6)).setPersisted(true).build());
            }
        } catch (RuntimeException unavailable) {
            Log.w("Raccord", "Periodic checks are unavailable. Check on launch instead.");
        }
    }

    private static void load(Context c) {
        if (loaded) return;
        installed = PlayerState.find(c, c.getPackageName());
        if (installed == null) return;
        loaded = true;
        SharedPreferences p = prefs(c);
        String version = p.getString("version", "");
        if (ReleaseInfo.newer(version, installed.versionName)) {
            try {
                candidate = new ReleaseInfo("v" + version, ReleaseInfo.DOWNLOAD + version + "/raccord.apk",
                        "sha256:" + p.getString("digest", ""), p.getInt("size", 0), "");
                state = State.AVAILABLE;
            } catch (IOException ignored) {
                p.edit().remove("version").apply();
            }
        } else {
            p.edit().remove("version").remove("notes").remove("digest").remove("size").remove(SESSION).apply();
            if (p.getLong("success", 0) > installed.lastUpdateTime) state = State.CURRENT;
        }
    }

    static String installedVersion(Context c) {
        load(c);
        return installed == null ? "–" : installed.versionName;
    }

    static boolean available(Context c) {
        load(c);
        return candidate != null;
    }

    static String version(Context c) {
        return available(c) ? candidate.version : "";
    }

    static String notes(Context c) {
        return available(c) ? prefs(c).getString("notes", "") : "";
    }

    static boolean busy() {
        return state == State.DOWNLOADING || state == State.CHECKING || state == State.CONFIRM;
    }

    private static ReleaseInfo latest(Context c) throws Exception {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        ReleaseTransport.fetch(c, ReleaseInfo.API, ReleaseInfo.MAX_METADATA, data);
        JSONObject release = new JSONObject(new String(data.toByteArray(), StandardCharsets.UTF_8));
        if (release.getBoolean("draft") || release.getBoolean("prerelease")) throw new IOException("Unstable");
        JSONArray assets = release.getJSONArray("assets");
        ReleaseInfo item = null;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            if ("raccord.apk".equals(asset.getString("name"))) {
                if (item != null || !"uploaded".equals(asset.getString("state"))) throw new IOException("Incomplete");
                item = new ReleaseInfo(release.getString("tag_name"), asset.getString("browser_download_url"),
                        asset.getString("digest"), asset.getLong("size"), release.optString("body"));
            }
        }
        if (item == null) throw new IOException("Missing APK");
        return item;
    }

    static void check(Context c, boolean manual) {
        startCheck(c, manual, null);
    }

    private static boolean startCheck(Context context, boolean manual, Runnable done) {
        Context c = context.getApplicationContext();
        load(c);
        if (installed == null || busy() || !ReleaseInfo.valid(installed.versionName)) return false;
        long age = System.currentTimeMillis() - prefs(c).getLong("attempt", 0);
        if (!manual && (!enabled(c) || (age >= 0 && age < TimeUnit.HOURS.toMillis(1)))) return false;
        prefs(c).edit().putLong("attempt", System.currentTimeMillis()).apply();
        state = State.CHECKING;
        WORK.execute(() -> {
            ReleaseInfo result = null;
            try {
                result = latest(c);
            } catch (Exception unavailable) {
                // No raw URL, system diagnostics or release response in logs.
                Log.i("Raccord", "Could not check the stable release");
            }
            ReleaseInfo found = result;
            MAIN.post(() -> {
                if (found == null) state = State.OFFLINE;
                else {
                    SharedPreferences.Editor edit = prefs(c).edit().putLong("success", System.currentTimeMillis());
                    if (ReleaseInfo.newer(found.version, installed.versionName)) {
                        candidate = found;
                        edit.putString("version", found.version).putString("digest", found.hash)
                                .putInt("size", found.size).putString("notes", found.notes);
                        state = State.AVAILABLE;
                    } else {
                        candidate = null;
                        edit.remove("version").remove("notes").remove("digest").remove("size");
                        state = State.CURRENT;
                    }
                    edit.apply();
                }
                if (done != null) done.run();
            });
        });
        return true;
    }

    @Override public boolean onStartJob(JobParameters params) {
        current = params;
        boolean started = startCheck(this, false, () -> {
            if (current == params) {
                current = null;
                jobFinished(params, false);
            }
        });
        if (!started) current = null;
        return started;
    }

    @Override public boolean onStopJob(JobParameters params) {
        current = null;
        return false;
    }

    private static void verify(Context c, File apk, ReleaseInfo release) throws Exception {
        PackageInfo here = PlayerState.find(c, c.getPackageName());
        PackageInfo next = c.getPackageManager().getPackageArchiveInfo(apk.getPath(), 0);
        if (here == null || next == null || !here.packageName.equals(next.packageName)
                || !release.version.equals(next.versionName) || !ReleaseInfo.newer(next.versionName, here.versionName)
                || PlayerState.code(next) <= PlayerState.code(here)) throw new IOException("Unexpected package");
        ApkVerifier.Result result = new ApkVerifier.Builder(apk).setMinCheckedPlatformVersion(26).build().verify();
        List<X509Certificate> signers = result.getSignerCertificates();
        if (!result.isVerified() || signers.size() != 1
                || !PlayerState.signer(here).equals(PlayerApp.fingerprint(signers.get(0).getEncoded()))) {
            throw new IOException("Unexpected update signer");
        }
    }

    static void install(Context context) {
        Context c = context.getApplicationContext();
        if (busy() || !available(c) || !c.getPackageManager().canRequestPackageInstalls()) return;
        final ReleaseInfo release = candidate;
        state = State.DOWNLOADING;
        WORK.execute(() -> {
            File apk = new File(c.getCacheDir(), "raccord-update.apk");
            try {
                MessageDigest hash = MessageDigest.getInstance("SHA-256");
                try (OutputStream out = new DigestOutputStream(new FileOutputStream(apk), hash)) {
                    ReleaseTransport.fetch(c, release.url, release.size, out);
                }
                byte[] digest = hash.digest();
                StringBuilder hex = new StringBuilder(64);
                for (byte b : digest) hex.append(Integer.toHexString((b & 255) + 256).substring(1));
                if (apk.length() != release.size || !hex.toString().equals(release.hash)) {
                    throw new IOException("Incomplete or corrupt download");
                }
                verify(c, apk, release);
                submit(c, apk);
            } catch (Exception | LinkageError | OutOfMemoryError problem) {
                Log.w("Raccord", "Update stopped before installation (" + problem.getClass().getSimpleName() + ")");
                MAIN.post(() -> state = State.ERROR);
            } finally {
                if (apk.exists() && !apk.delete()) Log.w("Raccord", "Temporary update file not removed");
            }
        });
    }

    private static void submit(Context c, File apk) throws IOException {
        PackageInstaller installer = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(c.getPackageName());
        params.setSize(apk.length());
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
        int sessionId = installer.createSession(params);
        boolean committed = false;
        try (PackageInstaller.Session session = installer.openSession(sessionId)) {
            try (FileInputStream in = new FileInputStream(apk);
                 OutputStream out = session.openWrite("base.apk", 0, apk.length())) {
                if (ReleaseInfo.copy(in, out, apk.length()) != apk.length()) throw new IOException("Incomplete session");
                session.fsync(out);
            }
            if (!prefs(c).edit().putInt(SESSION, sessionId).commit()) throw new IOException("Session not saved");
            Intent reply = new Intent(c, InstallResult.class).setAction(ACTION + sessionId);
            PendingIntent pending = PendingIntent.getBroadcast(c, sessionId, reply,
                    PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0));
            session.commit(pending.getIntentSender());
            committed = true;
            MAIN.post(() -> {
                if (state == State.DOWNLOADING) {
                    state = State.CONFIRM;
                    waitingSince = SystemClock.elapsedRealtime();
                }
            });
        } finally {
            if (!committed) {
                prefs(c).edit().remove(SESSION).apply();
                try { installer.abandonSession(sessionId); } catch (RuntimeException ignored) {}
            }
        }
    }

    static boolean received(Context c, Intent i) {
        if (i.getAction() == null || !i.getAction().startsWith(ACTION)) return false;
        int id = prefs(c).getInt(SESSION, -1);
        if (id < 0 || !i.getAction().equals(ACTION + id) ||
                id != i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)) return true;
        int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            load(c);
            confirmation = i.getParcelableExtra(Intent.EXTRA_INTENT);
            state = State.CONFIRM;
            waitingSince = SystemClock.elapsedRealtime();
        } else {
            confirmation = null;
            prefs(c).edit().remove(SESSION).apply();
            state = status == PackageInstaller.STATUS_SUCCESS ? State.CURRENT
                    : status == PackageInstaller.STATUS_FAILURE_ABORTED ? State.CANCELLED : State.ERROR;
        }
        return true;
    }

    static Intent takeConfirmation(Context c) {
        Intent reply = confirmation;
        confirmation = null;
        if (state == State.CONFIRM && reply == null && SystemClock.elapsedRealtime() - waitingSince > 90000) cancel(c);
        return reply;
    }

    static void cancel(Context c) {
        int id = prefs(c).getInt(SESSION, -1);
        prefs(c).edit().remove(SESSION).apply();
        if (id >= 0) {
            try { c.getPackageManager().getPackageInstaller().abandonSession(id); }
            catch (RuntimeException ignored) {}
        }
        confirmation = null;
        state = State.CANCELLED;
    }
}
