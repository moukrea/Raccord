package dev.cadence.companion;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import dev.cadence.copy.PlayerApp;

/** TV-first local copy and update manager. Each build and installation starts from an explicit click. */
public final class CopiesActivity extends TvPage {
    private static final String SELECT = "player";
    private static final int ALERTS = 42;
    private static final PlayerApp[] APPS = PlayerApp.values();
    private final TextView[] tabs = new TextView[APPS.length];
    private final PlayerState[] states = new PlayerState[APPS.length];
    private PlayerApp selected;
    private TextView heading, versions, note, action, open, store, alerts, discard, automatic;
    private CopyWork.Stage lastStage;
    private long checked;
    private int revision;
    private boolean chooseNewer;

    static Intent intent(Context c, PlayerApp p) {
        Intent i = new Intent(c, CopiesActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (p != null) i.putExtra(SELECT, p.original);
        return i;
    }

    private PlayerApp preferred(Intent i) {
        if ((CopyWork.busy() || CopyWork.stage == CopyWork.Stage.READY) && CopyWork.app != null) return CopyWork.app;
        for (PlayerApp p : APPS) if (p.original.equals(i.getStringExtra(SELECT))) return p;
        for (PlayerState state : states) if (state != null && state.newer()) return state.app;
        return CopyWork.app != null ? CopyWork.app : APPS[0];
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        page("Copies patchées", 43);
        CopyWork.initialize(this);
        Updates.initialize(this);
        tag(left, "LECTEURS ANDROID TV");
        for (PlayerApp app : APPS) {
            tabs[app.ordinal()] = button(left, "", 51, v -> {
                if (app != CopyWork.app && (CopyWork.busy() || CopyWork.stage == CopyWork.Stage.READY)) {
                    toast("Termine ou annule la copie en cours avant de changer de lecteur.");
                    return;
                }
                chooseNewer = false;
                selected = app;
                if (states[selected.ordinal()] == null) { load(); return; }
                refresh(true);
                if (action.getVisibility() == View.VISIBLE) action.requestFocus();
                else store.requestFocus();
            });
        }
        button(left, "Catalogue et achats Prime", 47, v -> startActivity(PrimeActivity.intent(this)));
        alerts = button(left, "", 47, v -> alerts());
        button(left, "Retour à l’accueil", 47, v -> home());
        heading = line(right, "", 24, 34, PAPER, true);
        versions = line(right, "", 16, 50, MUTED, false);
        note = line(right, "", 15, 60, AQUA, false);
        action = button(right, "", 41, v -> act());
        open = button(right, "Ouvrir la copie", 41, v -> Players.copy(this, selected));
        discard = button(right, "Annuler la préparation", 41, v -> CopyWork.stop());
        automatic = button(right, "", 41, v -> {
            String key = CopySettings.automatic(selected);
            prefs.edit().putBoolean(key, !prefs.getBoolean(key, true)).apply();
            refresh(false);
            toast("Réglage appliqué à la prochaine ouverture de la copie.");
        });
        store = button(right, "Voir l’original sur le Play Store", 41, v -> Players.store(this, selected.original));
        chooseNewer = b == null;
        selected = preferred(getIntent());
        if (b != null) {
            String id = b.getString(SELECT);
            for (PlayerApp app : APPS) if (app.original.equals(id)) selected = app;
        }
        refresh(false);
        tabs[selected.ordinal()].requestFocus();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        chooseNewer = true;
        selected = preferred(i);
        load();
        refresh(false);
        tabs[selected.ordinal()].requestFocus();
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString(SELECT, selected.original);
    }

    private void home() {
        startActivity(new Intent(this, Dashboard.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
        finish();
    }

    private void load() {
        checked = SystemClock.elapsedRealtime();
        int token = ++revision;
        snapshots(APPS, current -> {
            if (token != revision) return;
            checked = SystemClock.elapsedRealtime();
            System.arraycopy(current, 0, states, 0, current.length);
            if (chooseNewer) {
                chooseNewer = false;
                PlayerApp next = preferred(getIntent());
                if (next != selected && tabs[selected.ordinal()].hasFocus()) tabs[next.ordinal()].requestFocus();
                selected = next;
            }
            refresh(false);
        });
    }

    private void alerts() {
        if (Updates.enabled(this) && Updates.allowed(this)) {
            Updates.enable(this, false);
        } else if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, ALERTS);
        } else if (!Updates.allowed(this)) {
            try {
                startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
            } catch (RuntimeException e) {
                toast("Active les notifications de Raccord dans les paramètres Android.");
            }
        } else {
            Updates.enable(this, true);
            toast("Alerte après la mise à jour d’un lecteur officiel dont tu as créé une copie.");
        }
        refresh(false);
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code != ALERTS) return;
        boolean granted = results.length == 1 && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;
        Updates.enable(this, granted);
        if (!granted) toast("Les mises à jour restent visibles dans Raccord.");
        refresh(false);
    }

    private void allowInstall() {
        CopyWork.goingToSettings();
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName())));
        } catch (RuntimeException e) {
            try { startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)); }
            catch (RuntimeException unavailable) {
                toast("Dans les paramètres de sécurité, autorise Raccord à installer des applications.");
            }
        }
    }

    private void act() {
        if (CopyWork.stage == CopyWork.Stage.PREPARE) {
            CopyWork.stop();
            return;
        }
        if (CopyWork.stage == CopyWork.Stage.READY) {
            if (getPackageManager().canRequestPackageInstalls()) CopyWork.install();
            else allowInstall();
            return;
        }
        if (CopyWork.busy()) return;
        PlayerState s = states[selected.ordinal()];
        if (s == null) { load(); return; }
        if (!s.available()) {
            refresh(true);
            toast(s.reason());
            return;
        }
        String risk = "Le service peut refuser la connexion ou la lecture sur une copie.";
        String feature = selected == PlayerApp.PRIME && prefs.getBoolean(CopySettings.HIDE_EXTRAS, false)
                ? " Masquage des offres payantes activé." : "";
        new AlertDialog.Builder(this).setTitle("Préparer " + selected.title + " ?")
                .setMessage("Raccord va lire les APK installés, ajouter les réglages et signer la copie sur cette TV." + feature + "\n\n" +
                        "Le nom reste identique. Repère la bannière Raccord. Tes comptes et données restent dans l’original.\n\n" +
                        risk + " Garde Raccord et ses données pour conserver la clé des mises à jour.")
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Préparer", (dialog, id) -> {
                    CopyWork.prepare(this, s);
                    refresh(false);
                }).show();
    }

    private void refresh(boolean scan) {
        CopyWork.Stage stage = CopyWork.stage;
        if (scan || lastStage != stage || SystemClock.elapsedRealtime() - checked > 15000) load();
        lastStage = stage;
        boolean building = stage == CopyWork.Stage.PREPARE || stage == CopyWork.Stage.WRITE;
        boolean ready = stage == CopyWork.Stage.READY;
        boolean waiting = stage == CopyWork.Stage.WAIT;
        if (building) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (states[0] == null) {
            update(status, "Vérification…");
            for (PlayerApp p : APPS) update(tabs[p.ordinal()], p.title);
            update(alerts, "Alertes de mise à jour");
            update(heading, selected.title);
            update(versions, "Vérification des versions et des signatures…");
            for (TextView t : new TextView[]{action, open, automatic, store, discard}) t.setVisibility(View.GONE);
            return;
        }
        int changes = 0;
        for (PlayerState state : states) {
            if (state.newer()) changes++;
            update(tabs[state.app.ordinal()], (state.app == selected ? "●  " : "    ") + state.app.title +
                    "   ·   " + state.status());
        }
        PlayerState s = states[selected.ordinal()];
        update(status, changes == 0 ? "Sur cette TV" : changes + (changes > 1 ? " mises à jour" : " mise à jour"));
        update(alerts, !Updates.enabled(this) ? "Activer les alertes" :
                Updates.allowed(this) ? "●   Alertes de mise à jour" : "Notifications bloquées");
        update(heading, selected.title);
        update(versions, "Version officielle    " + PlayerState.version(s.source) +
                "\nCopie locale            " + PlayerState.version(s.installed));
        boolean mine = selected == CopyWork.app;
        boolean message = mine && !CopyWork.description().isEmpty() &&
                (stage != CopyWork.Stage.DONE || (s.own && !s.newer()));
        String help = s.available() ? s.newer() ? "L’original a changé. Recrée la copie avec la nouvelle version." :
                s.oldPatch() ? "Recrée la copie une fois pour pouvoir la régler depuis Raccord." :
                        selected == PlayerApp.PRIME ? "Règle le filtre des offres payantes dans Catalogue et achats Prime." :
                        "Adaptation automatique pendant la lecture. La copie utilise une clé propre à cette TV." : s.reason();
        update(note, message ? CopyWork.description() : help);
        note.setTextColor((mine && stage == CopyWork.Stage.ERROR) || !s.available() || s.oldPatch() ? WARM : AQUA);
        automatic.setVisibility(!building && !ready && !waiting && (s.available() || s.configurable())
                && !s.oldPatch() ? View.VISIBLE : View.GONE);
        update(automatic, "Adaptation de la copie   ·   " +
                (prefs.getBoolean(CopySettings.automatic(selected), true) ? "Auto" : "Désactivée"));
        action.setVisibility((s.available() || ready || building) && !waiting && stage != CopyWork.Stage.WRITE
                ? View.VISIBLE : View.GONE);
        update(action, building ? "Annuler la préparation" : ready ? getPackageManager().canRequestPackageInstalls() ?
                "Installer la copie" : "Autoriser l’installation" : s.installed == null ?
                "Créer la copie" : s.newer() ? "Mettre à jour la copie" : "Recréer la copie");
        open.setVisibility(s.own && !building && !ready && !waiting ? View.VISIBLE : View.GONE);
        discard.setVisibility(ready || waiting ? View.VISIBLE : View.GONE);
        update(discard, waiting ? "Annuler l’installation" : "Effacer la préparation");
        store.setVisibility(building || ready || waiting ? View.GONE : View.VISIBLE);
        update(foot, ready ? "Android demandera confirmation. L’original et la copie gardent des données séparées.\n" +
                "Tu pourras retirer l’autorisation d’installation dans les paramètres Android." :
                "Le Play Store met à jour l’original. Raccord te signale ensuite les copies à reconstruire.\n" +
                "Les services peuvent refuser la lecture. L’original reste installé.");
    }

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            CopyWork.Stage stage = CopyWork.stage;
            if (lastStage != stage || SystemClock.elapsedRealtime() - checked > 15000) {
                refresh(false);
            } else if (stage == CopyWork.Stage.PREPARE || stage == CopyWork.Stage.WRITE) {
                update(note, CopyWork.description());
            }
            Intent pending = CopyWork.takeConfirmation();
            if (pending != null) {
                try { startActivity(pending); }
                catch (RuntimeException e) {
                    CopyWork.stop();
                    toast("Impossible d’ouvrir la confirmation sur cette TV.");
                }
            }
            ui.postDelayed(this, CopyWork.busy() ? 400 : 1000);
        }
    };

    @Override public void onResume() {
        super.onResume();
        boolean fromSettings = CopyWork.returningFromSettings();
        if (Updates.enabled(this)) Updates.checkLater(this);
        refresh(true);
        if ((fromSettings || CopyWork.stage == CopyWork.Stage.READY) && action.isShown()) action.requestFocus();
        ticker.run();
    }

    @Override public void onPause() {
        revision++;
        ui.removeCallbacks(ticker);
        super.onPause();
    }
}
