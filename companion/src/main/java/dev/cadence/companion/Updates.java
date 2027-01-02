package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Build;

import dev.cadence.copy.CopyBuilder;
import dev.cadence.copy.PlayerApp;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Only compares installed package versions. There is no remote feed and no unattended install. */
public final class Updates extends JobService {
    private static final String CHANNEL = "copies";
    private static final int NOTICE = 7300;
    private static final int JOB = 7310;
    private static final ExecutorService CHECKS = Executors.newSingleThreadExecutor();
    private static BroadcastReceiver listener;
    private Future<?> running;

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("cadence", MODE_PRIVATE);
    }

    static boolean enabled(Context context) {
        for (PlayerApp app : PlayerApp.values()) if (enabled(context,app)) return true;
        return false;
    }

    static boolean enabled(Context context, PlayerApp app) {
        SharedPreferences p = prefs(context);
        // Existing installations used one switch for both copies.
        return p.getBoolean("notify." + app.copy,p.getBoolean("notifyCopies",false));
    }

    static boolean allowed(Context c) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        NotificationChannel channel = m.getNotificationChannel(CHANNEL);
        return m.areNotificationsEnabled() && (channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE);
    }

    static void enable(Context c, PlayerApp app, boolean yes) {
        prefs(c).edit().putBoolean("notify." + app.copy,yes).apply();
        initialize(c);
        checkLater(c);
    }

    static void initialize(Context context) {
        Context c = context.getApplicationContext();
        c.getSystemService(NotificationManager.class).cancel(NOTICE + 1);
        JobScheduler scheduler = c.getSystemService(JobScheduler.class);
        if (!enabled(c)) {
            scheduler.cancel(JOB);
            if (listener != null) {
                c.unregisterReceiver(listener);
                listener = null;
            }
            return;
        }
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, tr("Copy updates"), NotificationManager.IMPORTANCE_DEFAULT));
        if (scheduler.getPendingJob(JOB) == null) {
            JobInfo job = new JobInfo.Builder(JOB, new ComponentName(c, Updates.class))
                    .setPeriodic(TimeUnit.HOURS.toMillis(6)).setPersisted(true).build();
            scheduler.schedule(job);
        }
        if (listener != null) return;
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addDataScheme("package");
        listener = new BroadcastReceiver() {
            @Override public void onReceive(Context ctx, Intent intent) {
                if (intent.getData() == null || (Intent.ACTION_PACKAGE_REMOVED.equals(intent.getAction())
                        && intent.getBooleanExtra(Intent.EXTRA_REPLACING, false))) return;
                String id = intent.getData().getSchemeSpecificPart();
                for (PlayerApp app : PlayerApp.values()) {
                    if (app.original.equals(id) || app.copy.equals(id)) {
                        checkLater(ctx);
                        return;
                    }
                }
            }
        };
        if (Build.VERSION.SDK_INT >= 33) c.registerReceiver(listener, filter, Context.RECEIVER_NOT_EXPORTED);
        else c.registerReceiver(listener, filter);
    }

    static void checkLater(Context context) {
        Context c = context.getApplicationContext();
        CHECKS.execute(() -> check(c));
    }

    private static void check(Context c) {
        NotificationManager manager = c.getSystemService(NotificationManager.class);
        SharedPreferences p = prefs(c);
        for (PlayerApp app : PlayerApp.values()) {
            if (Thread.currentThread().isInterrupted()) return;
            int id = NOTICE + (app == PlayerApp.PRIME ? 0 : 2);
            String key = "noticed." + app.copy;
            PlayerState state = new PlayerState(c, app);
            if (!state.updateAvailable() || !enabled(c,app)) {
                manager.cancel(id);
                if (p.contains(key)) p.edit().remove(key).apply();
                continue;
            }
            // Positive versions come from Google Play. Negative values identify local patch revisions.
            long token = state.newer() ? state.officialVersion : -1L - CopyBuilder.requiredRevision(app);
            if (!allowed(c) || p.getLong(key, -1) == token) continue;
            Intent open = CopiesActivity.intent(c, app);
            PendingIntent action = PendingIntent.getActivity(c, id, open,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Notification n = new Notification.Builder(c, CHANNEL)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle(app.title + tr(" · Update copy"))
                    .setContentText(state.newer() ? tr("The original changed. Open Raccord to rebuild the copy.")
                            : tr("Raccord has a new patch. Rebuild the copy to apply it."))
                    .setContentIntent(action).setAutoCancel(true).setOnlyAlertOnce(true).build();
            try {
                manager.notify(id, n);
                p.edit().putLong(key, token).apply();
            } catch (SecurityException ignored) {
                // Android may have just revoked notifications. The TV screen still shows the update.
            }
        }
    }

    @Override public boolean onStartJob(JobParameters params) {
        running = CHECKS.submit(() -> {
            try { check(getApplicationContext()); }
            finally { if (!Thread.currentThread().isInterrupted()) jobFinished(params, false); }
        });
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        if (running != null) running.cancel(true);
        return true;
    }
}
