package dev.cadence.companion;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.util.Log;

import dev.cadence.copy.PlayerApp;

/** Read-only, per-player switches. No account data, control commands or content cross this boundary. */
public final class CopySettings extends ContentProvider {
    static final String HIDE_EXTRAS = "prime.catalogue.filter.v1";
    static final String RESUME = "prime.playback.retry.v1";
    static final String HIDDEN = "prime.tabs.hidden", START = "prime.tabs.start";

    static String automatic(PlayerApp player) { return "auto." + player.copy; }

    @Override public boolean onCreate() { return true; }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        Context c = getContext();
        if (c == null || !"switches".equals(method)) return null;
        final int uid = Binder.getCallingUid();
        // Authenticate the Binder UID directly. A package string supplied by the caller is
        // neither necessary nor sufficient. Shared UIDs are refused even for a known signer.
        long token = Binder.clearCallingIdentity();
        try {
            String[] packages = c.getPackageManager().getPackagesForUid(uid);
            if (packages == null || packages.length != 1) return null;
            for (PlayerApp app : PlayerApp.values()) {
                if (!app.copy.equals(packages[0])) continue;
                PlayerState state = new PlayerState(c, app);
                if (!state.configurable() || state.installed.applicationInfo.uid != uid) {
                    Log.w("RaccordSettings", "Unverified local copy");
                    return null;
                }
                SharedPreferences p = c.getSharedPreferences("cadence", Context.MODE_PRIVATE);
                Bundle flags = new Bundle();
                flags.putBoolean("automatic", p.getBoolean(automatic(app), true));
                flags.putBoolean("catalogue", app == PlayerApp.PRIME && p.getBoolean(HIDE_EXTRAS, false));
                if (app == PlayerApp.PRIME) {
                    flags.putBoolean("resume", state.currentPatch() && flags.getBoolean("automatic")
                            && p.getBoolean(RESUME, false));
                    flags.putInt("hidden", p.getInt(HIDDEN, 0));
                    flags.putInt("start", p.getInt(START, 0));
                }
                Log.i("RaccordSettings", "Local settings delivered");
                return flags;
            }
        } catch (RuntimeException problem) {
            Log.w("RaccordSettings", "Cannot verify local settings caller");
        } finally {
            Binder.restoreCallingIdentity(token);
        }
        return null;
    }

    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
