package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import android.content.Intent;
import android.provider.Settings;

/** The official players share one service and one Android permission flow. */
abstract class ObserverPage extends TvPage {
    private static final int GUIDE = 101;

    void guide(boolean automatic) {
        startActivityForResult(new Intent(this, GuideActivity.class).putExtra("automatic", automatic), GUIDE);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == GUIDE && result == RESULT_OK && data != null) {
            boolean auto = data.getBooleanExtra("automatic", true);
            if (!SyncService.running || prefs.getBoolean("automatic", false) != auto) choose(auto);
        }
    }

    void choose(boolean auto) {
        if (SyncService.running && prefs.getBoolean("automatic", false) == auto) {
            prefs.edit().putBoolean("enabled", false).apply();
            stopService(new Intent(this, SyncService.class));
            return;
        }
        if (!SyncService.canObserve(this) || auto && !Settings.canDrawOverlays(this)) {
            guide(auto);
            return;
        }
        if (!prefs.getBoolean(Targets.IDS[0], true) && !prefs.getBoolean(Targets.IDS[1], true)
                && !prefs.getBoolean(Targets.IDS[2], true)) {
            toast(tr("Choose at least one official app."));
            return;
        }
        prefs.edit().putBoolean("enabled", true).putBoolean("automatic", auto).apply();
        try {
            startForegroundService(new Intent(this, SyncService.class));
        } catch (RuntimeException e) {
            prefs.edit().putBoolean("enabled", false).apply();
            toast(tr("Android could not start the service."));
        }
    }
}
