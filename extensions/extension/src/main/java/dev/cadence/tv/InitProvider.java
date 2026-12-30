package dev.cadence.tv;

import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

/** Private startup component. No exported operations, app data or additional permissions. */
public final class InitProvider extends ContentProvider {
    @Override public boolean onCreate() {
        try {
            Context c = getContext();
            if (Build.VERSION.SDK_INT >= 26 && c != null && c.getApplicationContext() instanceof Application) {
                Application app = (Application) c.getApplicationContext();
                app.registerActivityLifecycleCallbacks(new WindowController());
                Log.i(Playback.TAG, "Observer ready on API " + Build.VERSION.SDK_INT);
            }
        } catch (RuntimeException | LinkageError e) {
            Log.w(Playback.TAG, "Initialization unavailable (" + e.getClass().getSimpleName() + ")");
        }
        return true;
    }

    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
