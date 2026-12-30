package dev.cadence.companion;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

public final class Boot extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) return;
        if (Updates.enabled(c)) {
            Updates.initialize(c);
            Updates.checkLater(c);
        }
        SharedPreferences p = c.getSharedPreferences("cadence", Context.MODE_PRIVATE);
        if (!p.getBoolean("boot", false) || !p.getBoolean("enabled", false) || !SyncService.canObserve(c)) return;
        try {
            c.startForegroundService(new Intent(c, SyncService.class));
        } catch (RuntimeException e) {
            p.edit().putBoolean("enabled", false).apply();
        }
    }
}
