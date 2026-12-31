package dev.cadence.tv;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import dev.cadence.core.PrimeTabs;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Read switches on resume. The only request contains constant strings, never UI or playback data. */
final class LocalOptions {
    static final ExecutorService READER = Executors.newSingleThreadExecutor(
            task -> new Thread(task, "RaccordSettings"));
    static final LocalOptions DEFAULT = new LocalOptions(true,false);
    final boolean automatic, catalogue, resume;
    final PrimeTabs tabs;

    private LocalOptions(boolean automatic, boolean catalogue) {
        this(automatic, catalogue, 0, 0, false);
    }

    private LocalOptions(boolean automatic, boolean catalogue, int hidden, int start, boolean resume) {
        this.automatic = automatic;
        this.resume = automatic && resume;
        tabs = new PrimeTabs(catalogue, hidden, start);
        this.catalogue = tabs.enabled();
    }

    static LocalOptions read(Context c) {
        String name = c.getApplicationInfo().packageName;
        boolean managedPrime = "dev.cadence.alt.prime".equals(name);
        boolean prime = managedPrime || "com.amazon.amazonvideo.livingroom".equals(name);
        if (!prime && !"dev.cadence.alt.disney".equals(name)) return DEFAULT;
        try {
            ApplicationInfo app = c.getPackageManager().getApplicationInfo(name, PackageManager.GET_META_DATA);
            Bundle meta = app.metaData;
            if (meta == null) {
                if (managedPrime) Log.w(Playback.TAG, "No local metadata");
                return DEFAULT;
            }
            if (meta.getBoolean("dev.cadence.tv.managed", false)) {
                Bundle flags = c.getContentResolver().call(
                        Uri.parse("content://dev.cadence.companion.control"), "switches", null, null);
                if (flags == null) {
                    Log.w(Playback.TAG, "Manager did not return local settings");
                    return DEFAULT;
                }
                Log.i(Playback.TAG, "Local settings received");
                return new LocalOptions(flags.getBoolean("automatic", true),
                        managedPrime && flags.getBoolean("catalogue", false),
                        managedPrime ? flags.getInt("hidden") : 0, managedPrime ? flags.getInt("start") : 0,
                        managedPrime && flags.getBoolean("resume", false));
            }
            // Standalone Morphe builds only enable the explicitly selected, optional Prime patch.
            if (prime && meta.getBoolean("dev.cadence.tv.catalogue", false)) return new LocalOptions(true,true);
        } catch (PackageManager.NameNotFoundException | RuntimeException | LinkageError ignored) {
            // The manager can be uninstalled. No catalogue inspection without an explicit opt-in.
            Log.w(Playback.TAG, "Local settings unavailable (" + ignored.getClass().getSimpleName() + ")");
        }
        return DEFAULT;
    }
}
