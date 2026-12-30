package dev.cadence.companion;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import dev.cadence.copy.PlayerApp;

final class Players {
    private Players() {}

    static boolean present(Context context, String id) {
        try {
            return context.getPackageManager().getApplicationInfo(id, 0).enabled;
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return false;
        }
    }

    static void store(TvPage page, String id) {
        try {
            page.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + id))
                    .setPackage("com.android.vending"));
        } catch (RuntimeException e) {
            page.toast("Play Store indisponible sur cet appareil.");
        }
    }

    static void official(TvPage page, String id) {
        if (!present(page, id)) store(page, id);
        else launch(page, id, "Impossible d’ouvrir l’application officielle.");
    }

    static void copy(TvPage page, PlayerApp app) {
        page.snapshots(new PlayerApp[]{app}, states -> {
            if (!states[0].own) {
                page.toast("Cette copie n’est pas signée par Raccord sur cette TV.");
                return;
            }
            launch(page, app.copy, "Impossible d’ouvrir la copie. L’original reste disponible.");
        });
    }

    private static void launch(TvPage page, String id, String error) {
        try {
            Intent i = page.getPackageManager().getLeanbackLaunchIntentForPackage(id);
            if (i == null) throw new IllegalStateException();
            page.startActivity(i);
        } catch (RuntimeException e) {
            page.toast(error);
        }
    }
}
