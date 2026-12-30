package dev.cadence.companion;

import android.app.AlertDialog;
import android.content.Intent;
import dev.cadence.copy.PlayerApp;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Display;
import android.widget.TextView;

import dev.cadence.android.DisplayModes;
import dev.cadence.core.Rates.Mode;

import java.util.ArrayList;
import java.util.TreeSet;

/** Home for the two automatic paths. No per-app FPS settings. */
public final class Dashboard extends TvPage {
    private static final int GUIDE = 101;
    private TextView current, details, automatic, observe, boot, copies;
    private final TextView[] targets = new TextView[Targets.IDS.length];

    static String hz(double value) {
        return RateText.hz(value);
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        page("Raccord", 54);
        CopyWork.initialize(this);
        Updates.initialize(this);
        tag(left, "FRÉQUENCE DE L’ÉCRAN");
        current = line(left, "", 44, 54, PAPER, true);
        details = line(left, "", 16, 53, MUTED, false);
        details.setMaxLines(3);
        automatic = button(left, "", 43, v -> choose(true));
        observe = button(left, "", 43, v -> choose(false));
        copies = button(left, "Copies patchées", 49,
                v -> startActivity(CopiesActivity.intent(this, null)));
        button(left, "Prime Video   ·   Catalogue et achats", 43,
                v -> startActivity(PrimeActivity.intent(this)));
        tag(right, "LECTEURS OFFICIELS   ·   OUVRIR ET RÉGLER");
        for (int i = 0; i < targets.length; i++) {
            final int ix = i;
            targets[i] = button(right, "", 46, v -> player(ix));
        }
        boot = button(right, "", 46, v -> toggle("boot", false));
        button(right, "Guide ADB et autorisations", 46, v -> guide(true));
        automatic.requestFocus();
    }

    private void player(int index) {
        String id = Targets.IDS[index];
        String title = Targets.NAMES[index];
        boolean watch = prefs.getBoolean(id, true);
        boolean installed = Players.present(this, id);
        PlayerApp supported = null;
        for (PlayerApp app : PlayerApp.values()) if (app.original.equals(id)) supported = app;
        PlayerApp app = supported;
        ArrayList<String> actions = new ArrayList<>();
        actions.add(installed ? "Ouvrir " + title : "Voir sur le Play Store");
        actions.add(watch ? "Désactiver le suivi" : "Activer le suivi");
        if (app != null) {
            actions.add("Gérer la copie patchée");
            if (app == PlayerApp.PRIME) actions.add("Catalogue et achats");
        }
        new AlertDialog.Builder(this).setTitle(title + "   ·   Application officielle")
                .setItems(actions.toArray(new String[0]), (dialog, choice) -> {
                    if (choice == 0) Players.official(this, id);
                    else if (choice == 1) toggle(id, true);
                    else if (choice == 2) startActivity(CopiesActivity.intent(this, app));
                    else if (choice == 3) startActivity(PrimeActivity.intent(this));
                }).setNegativeButton("Retour", null).show();
    }

    private void toggle(String key, boolean def) {
        prefs.edit().putBoolean(key, !prefs.getBoolean(key, def)).apply();
        refresh();
    }

    private String flag(String key, boolean def) {
        return prefs.getBoolean(key, def) ? "●   " : "○   ";
    }

    private void guide(boolean automatic) {
        startActivityForResult(new Intent(this, GuideActivity.class).putExtra("automatic", automatic), GUIDE);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == GUIDE && result == RESULT_OK && data != null) {
            boolean auto = data.getBooleanExtra("automatic", true);
            if (!SyncService.running || prefs.getBoolean("automatic", false) != auto) choose(auto);
        }
    }

    private void choose(boolean auto) {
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
            toast("Sélectionne au moins un lecteur officiel.");
            return;
        }
        prefs.edit().putBoolean("enabled", true).putBoolean("automatic", auto).apply();
        try {
            startForegroundService(new Intent(this, SyncService.class));
        } catch (RuntimeException e) {
            prefs.edit().putBoolean("enabled", false).apply();
            toast("Android a refusé le lancement du service.");
        }
    }

    private void refresh() {
        Display d = getWindowManager().getDefaultDisplay();
        Mode now = DisplayModes.of(d.getMode());
        TreeSet<Double> rates = new TreeSet<>();
        for (Mode m : DisplayModes.list(d)) {
            if (m.width == now.width && m.height == now.height) rates.add(m.hz);
        }
        ArrayList<String> labels = new ArrayList<>();
        for (double rate : rates) labels.add(hz(rate));
        update(current, hz(now.hz) + " Hz");
        String list = labels.size() > 1 ? String.join("  ·  ", labels) + " Hz" : "Une seule fréquence disponible";
        update(details, now.width + " × " + now.height + " px\n" + list);
        boolean auto = prefs.getBoolean("automatic", false);
        boolean ready = SyncService.canObserve(this) && Settings.canDrawOverlays(this);
        update(status, (SyncService.running ? (auto ? "Auto   ·   " : "Observation   ·   ") : "") + SyncService.status);
        update(automatic, SyncService.running && auto ? "Arrêter l’adaptation" :
                ready ? "Adapter automatiquement" : "Configurer l’adaptation automatique");
        update(observe, SyncService.running && !auto ? "Arrêter l’observation" : "Observer sans changer l’écran");
        for (int i = 0; i < targets.length; i++) {
            update(targets[i], flag(Targets.IDS[i], true) + Targets.NAMES[i] + "    ›");
            describe(targets[i], Targets.NAMES[i] + ", suivi "
                    + (prefs.getBoolean(Targets.IDS[i], true) ? "activé" : "désactivé"));
        }
        update(boot, flag("boot", false) + "Relancer au démarrage");
        describe(boot, "Relancer au démarrage, " + (prefs.getBoolean("boot", false) ? "oui" : "non"));
        update(copies, CopyWork.busy() ? "Copies patchées   ·   En cours" :
                CopyWork.stage == CopyWork.Stage.READY ? "Copies patchées   ·   Prête à installer" :
                "Copies patchées   ·   Sans ADB");
        update(foot, !SyncService.last.isEmpty() ? SyncService.last :
                "L’adaptation suit la cadence de chaque vidéo et se retire en fin de lecture.\n" +
                (ready ? "Un bref écran noir peut accompagner le changement de fréquence."
                        : "Le suivi des applis officielles demande ADB une fois. Les copies sont facultatives."));
    }

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            refresh();
            ui.postDelayed(this, 750);
        }
    };

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        // A translucent Android TV Settings panel can already trigger onResume underneath it.
        if (focused && CopyWork.returningFromSettings()) {
            startActivity(CopiesActivity.intent(this, CopyWork.app));
        }
    }

    @Override public void onResume() {
        super.onResume();
        if (Updates.enabled(this)) Updates.checkLater(this);
        ticker.run();
    }

    @Override public void onPause() {
        ui.removeCallbacks(ticker);
        super.onPause();
    }
}
