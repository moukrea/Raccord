package dev.cadence.companion;

import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;

/** Local, interactive guide. No network discovery and no debugging commands are issued by the TV. */
public final class GuideActivity extends TvPage {
    private int step;
    private boolean automatic;
    private TextView heading, body, commands, dump, overlay, next, back, settings;
    private boolean wasReady;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        automatic = getIntent().getBooleanExtra("automatic", true);
        page("Guide ADB", 67);
        heading = line(left, "", 24, 44, PAPER, true);
        body = line(left, "", 17, 139, MUTED, false);
        commands = line(left, "", 13, 135, AQUA, false);
        commands.setTypeface(Typeface.MONOSPACE);
        commands.setTextIsSelectable(false);
        tag(right, "ACCÈS SUR CETTE TV");
        dump = line(right, "", 16, 33, PAPER, true);
        overlay = line(right, "", 16, 33, PAPER, true);
        next = button(right, "", 47, v -> advance());
        back = button(right, "", 47, v -> previous());
        settings = button(right, "", 47, v -> openSettings());
        step = ready() || SyncService.canObserve(this) ? 2 : 0;
        if (b != null) step = b.getInt("step", step);
        pageContent();
        next.requestFocus();
    }

    private boolean ready() {
        return SyncService.canObserve(this) && (!automatic || Settings.canDrawOverlays(this));
    }

    private void advance() {
        if (step < 2) {
            step++;
            pageContent();
        } else if (ready()) {
            setResult(RESULT_OK, new Intent().putExtra("automatic", automatic));
            finish();
        } else if (automatic && SyncService.canObserve(this)) {
            openSettings();
        } else {
            toast("DUMP manque encore. Vérifie l’identifiant ADB et accepte la connexion sur la TV.");
        }
    }

    private void previous() {
        if (step == 0) finish();
        else {
            step--;
            pageContent();
            next.requestFocus();
        }
    }

    private void openSettings() {
        try {
            if (step == 2 && automatic) {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            } else {
                startActivity(new Intent(step == 0 ? Settings.ACTION_SETTINGS : Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
            }
        } catch (RuntimeException problem) {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            catch (RuntimeException unavailable) { toast("Ouvre les paramètres de la TV avec la télécommande."); }
        }
    }

    private void pageContent() {
        commands.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, dp(step == 2 ? 12 : 13));
        commands.setTextScaleX(step == 2 ? 0.94f : 1f);
        update(status, "Étape " + (step + 1) + " sur 3");
        update(back, step == 0 ? "Retour à l’accueil" : "Étape précédente");
        settings.setVisibility(step == 2 && !automatic ? View.GONE : View.VISIBLE);
        if (step == 0) {
            update(heading, "Préparer la TV et l’ordinateur");
            update(body, "Sur la TV, ouvre Paramètres › Système ou Préférences de l’appareil › À propos. Appuie 7 fois sur Build.\n\nDans Options pour les développeurs, active le débogage USB ou réseau. Utilise uniquement ton réseau privé.");
            update(commands, automatic ? "Sur l’ordinateur, décompresse le pack Raccord.\nOuvre Demarrer.html et installe Platform-Tools.\n\nAssistant pour l’adaptation automatique\nWindows   .\\setup-tv.ps1\nMac/Linux bash setup-tv.sh --guide" :
                    "Sur l’ordinateur, installe Android SDK Platform-Tools.\nOuvre le terminal dans le dossier de l’outil adb.\n\nSous Windows, utilise .\\adb.exe.\nL’observation seule ne demande que DUMP.");
            update(settings, "Paramètres de la TV");
        } else if (step == 1) {
            update(heading, "Relier l’ordinateur à la TV");
            update(body, "Utilise un câble USB de données si la TV le permet. Pour le réseau, relève l’adresse IP et le port affichés. Si un code d’association est proposé, utilise d’abord le port d’association, puis celui de connexion.\n\nConfirme la demande de ton ordinateur sur la TV.");
            update(commands, "adb pair IP:PORT_ASSOCIATION     (si proposé)\nadb connect IP:PORT_CONNEXION    (réseau)\nadb devices\n\nGarde l’identifiant de la TV marqué « device ».");
            update(settings, "Options développeur");
        } else {
            update(heading, "Autoriser la mesure" + (automatic ? " et l’adaptation" : ""));
            update(body, "Remplace ID par l’identifiant affiché par adb devices.\nUtilise le script pour ton système. Si tu as déjà suivi l’assistant, vérifie les accès à droite.\n\nLes commandes adb sont une alternative au script.");
            update(commands, "bash setup-tv.sh ID " + (automatic ? "--auto" : "--observe") +
                    "\nWindows   .\\setup-tv.ps1 -Serial ID -Mode " + (automatic ? "auto" : "observe") + "\n\n" +
                    "adb -s ID shell pm grant dev.cadence.companion android.permission.DUMP" +
                    (automatic ? "\nadb -s ID shell appops set dev.cadence.companion SYSTEM_ALERT_WINDOW allow" : ""));
            update(settings, "Accès de superposition");
        }
        update(foot, "DUMP donne accès aux diagnostics Android. Raccord lit localement les surfaces et les horaires des images.\n" +
                (step == 2 ? "Coupe le débogage après configuration. Pour retirer les accès, utilise setup-tv.sh ID --revoke."
                        : "La superposition de 1 pixel sert à demander une fréquence. Raccord n’a aucun accès réseau."));
        refresh();
    }

    private void refresh() {
        boolean diagnostics = SyncService.canObserve(this);
        boolean draws = Settings.canDrawOverlays(this);
        update(dump, (diagnostics ? "●   " : "○   ") + "Diagnostics DUMP");
        dump.setTextColor(diagnostics ? AQUA : MUTED);
        update(overlay, automatic ? (draws ? "●   " : "○   ") + "Superposition" : "Superposition facultative");
        overlay.setTextColor(draws && automatic ? AQUA : MUTED);
        boolean done = ready();
        if (done && !wasReady && step != 2) {
            wasReady = true;
            step = 2;
            pageContent();
            return;
        }
        wasReady = done;
        update(next, step < 2 ? "Continuer" : done ? (automatic ? "Activer l’adaptation" : "Observer la lecture") :
                automatic && diagnostics ? "Autoriser la superposition" : "Vérifier les accès");
    }

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            refresh();
            ui.postDelayed(this, 750);
        }
    };

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("step", step);
    }

    @Override public void onResume() {
        super.onResume();
        ticker.run();
    }

    @Override public void onPause() {
        ui.removeCallbacks(ticker);
        super.onPause();
    }
}
