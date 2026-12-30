package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import com.android.apksig.ApkVerifier;
import dev.cadence.copy.PlayerApp;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.concurrent.Executors;

/** User-requested installation only. The add-on must match the installed manager, including its signer. */
final class ModuleInstall {
    private static final String ACTION = "dev.cadence.companion.MODULE.";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final java.util.concurrent.ExecutorService WORK = Executors.newSingleThreadExecutor();
    private static final String PREFS = "moduleSession";
    static boolean downloading;
    private static Intent confirmation;
    static String message = "";

    static int session(Context c) {
        return c.getSharedPreferences(PREFS, 0).getInt("id", -1);
    }

    private static void clear(Context c) {
        c.getSharedPreferences(PREFS, 0).edit().clear().apply();
        confirmation = null;
    }

    static void cancel(Context c) {
        int id = session(c);
        if (id >= 0) {
            try { c.getPackageManager().getPackageInstaller().abandonSession(id); }
            catch (RuntimeException ignored) {}
        }
        clear(c);
        message = tr("Installation cancelled in Android.");
    }

    static Intent take() {
        Intent reply = confirmation;
        confirmation = null;
        return reply;
    }

    static void install(Context context) {
        Context c = context.getApplicationContext();
        if (downloading || session(c) >= 0 || !c.getPackageManager().canRequestPackageInstalls()) return;
        downloading = true;
        message = tr("Downloading the signed patch module…");
        WORK.execute(() -> {
            File tmp = new File(c.getCacheDir(), "module.apk");
            try {
                PackageInfo here = PlayerState.find(c, c.getPackageName());
                if (here == null || !ReleaseInfo.valid(here.versionName)) throw new IOException();
                String address = ReleaseInfo.DOWNLOAD + here.versionName + "/raccord-morphe.apk";
                try (FileOutputStream stream = new FileOutputStream(tmp)) {
                    ReleaseTransport.patches(c, address, ReleaseInfo.MAX_APK, stream);
                }
                PackageInfo module = c.getPackageManager().getPackageArchiveInfo(tmp.getPath(), 0);
                if (module == null || !PatchClient.MODULE.equals(module.packageName)
                        || !here.versionName.equals(module.versionName)
                        || PlayerState.code(here) != PlayerState.code(module)) throw new IOException();
                ApkVerifier.Result apk = new ApkVerifier.Builder(tmp).setMinCheckedPlatformVersion(26).build().verify();
                if (!apk.isVerified() || apk.getSignerCertificates().size() != 1 ||
                        !PlayerState.signer(here).equals(PlayerApp.fingerprint(apk.getSignerCertificates().get(0).getEncoded()))) {
                    throw new IOException();
                }
                submit(c, tmp);
                MAIN.post(() -> {
                    downloading = false;
                    if (session(c) >= 0) message = tr("Confirm the installation in Android.");
                });
            } catch (Exception | LinkageError | OutOfMemoryError problem) {
                Log.w("Raccord", "Could not install module (" + problem.getClass().getSimpleName() + ")");
                MAIN.post(() -> {
                    clear(c);
                    downloading = false;
                    message = tr("Module unavailable. Check your connection or install the matching raccord-morphe.apk.");
                });
            } finally { tmp.delete(); }
        });
    }

    private static void submit(Context c, File apk) throws IOException {
        PackageInstaller installer = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(PatchClient.MODULE);
        params.setSize(apk.length());
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
        int id = installer.createSession(params);
        boolean committed = false;
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (FileInputStream in = new FileInputStream(apk); OutputStream out = session.openWrite("base.apk", 0, apk.length())) {
                if (ReleaseInfo.copy(in, out, apk.length()) != apk.length()) throw new IOException();
                session.fsync(out);
            }
            if (!c.getSharedPreferences(PREFS, 0).edit().putInt("id", id).commit()) throw new IOException();
            PendingIntent reply = PendingIntent.getBroadcast(c, id,
                    new Intent(c, InstallResult.class).setAction(ACTION + id),
                    PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0));
            session.commit(reply.getIntentSender());
            committed = true;
        } finally {
            if (!committed) {
                try { installer.abandonSession(id); } catch (RuntimeException ignored) {}
            }
        }
    }

    static boolean received(Context c, Intent i) {
        if (i.getAction() == null || !i.getAction().startsWith(ACTION)) return false;
        int id = session(c);
        if (id < 0 || !i.getAction().equals(ACTION + id) || id != i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)) return true;
        int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            confirmation = i.getParcelableExtra(Intent.EXTRA_INTENT);
            message = tr("Confirm the installation in Android.");
        } else {
            clear(c);
            message = status == PackageInstaller.STATUS_SUCCESS ? tr("Patch module installed.") :
                    status == PackageInstaller.STATUS_FAILURE_ABORTED ? tr("Installation cancelled in Android.") :
                            tr("Android blocked installation. Check your permissions.");
        }
        return true;
    }
}
