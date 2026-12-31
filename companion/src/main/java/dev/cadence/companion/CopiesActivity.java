package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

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
    private TextView heading, versions, note, action, open, store, alerts, discard, automatic, extras;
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
        for (PlayerState state : states) if (state != null && state.updateAvailable()) return state.app;
        return CopyWork.app != null ? CopyWork.app : APPS[0];
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        page(tr("Patched copies"), 43);
        CopyWork.initialize(this);
        Updates.initialize(this);
        tag(left, tr("Android TV players"));
        for (PlayerApp app : APPS) {
            tabs[app.ordinal()] = button(left, "", 46, v -> {
                if (app != CopyWork.app && (CopyWork.busy() || CopyWork.stage == CopyWork.Stage.READY)) {
                    toast(tr("Finish or cancel the current copy before switching players."));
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
        extras = button(left, tr("Morphe patches"), 44, v -> {
            if (CopyWork.busy() || CopyWork.stage == CopyWork.Stage.READY) {
                toast(tr("Finish or cancel the current copy before switching players."));
                return;
            }
            startActivity(new Intent(this, PatchesActivity.class).putExtra(SELECT, selected.original));
        });
        button(left, tr("Prime offers and purchases"), 44, v -> startActivity(PrimeActivity.intent(this)));
        alerts = button(left, "", 44, v -> alerts());
        button(left, tr("Back to home"), 44, v -> home());
        heading = line(right, "", 24, 34, PAPER, true);
        versions = line(right, "", 16, 50, MUTED, false);
        note = line(right, "", 15, 60, ACCENT, false);
        action = button(right, "", 41, v -> act());
        open = button(right, tr("Open copy"), 41, v -> Players.copy(this, selected));
        discard = button(right, tr("Cancel preparation"), 41, v -> CopyWork.stop());
        automatic = button(right, "", 41, v -> {
            String key = CopySettings.automatic(selected);
            prefs.edit().putBoolean(key, !prefs.getBoolean(key, true)).apply();
            refresh(false);
            toast(tr("Your change takes effect when you reopen the copy."));
        });
        store = button(right, tr("View original on Google Play"), 41, v -> Players.store(this, selected.original));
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
                toast(tr("Allow notifications for Raccord in Android settings."));
            }
        } else {
            Updates.enable(this, true);
            toast(tr("Raccord will tell you when a player or patch update is available."));
        }
        refresh(false);
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code != ALERTS) return;
        boolean granted = results.length == 1 && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;
        Updates.enable(this, granted);
        if (!granted) toast(tr("You can still see updates in Raccord."));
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
                toast(tr("In Security settings, allow Raccord to install apps."));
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
        String risk = tr("A service may refuse sign-in or playback in a copy.");
        String extra = "";
        try {
            PatchStore patches = new PatchStore(this, selected);
            java.util.List<PatchStore.Source> sources = patches.read();
            if (!PatchStore.identity(sources).equals(s.patchSet)) { load(); toast(tr("Source changed. Try again.")); return; }
            for (PatchStore.Source source : sources) if (!source.selected.isEmpty()) {
                extra += "\n" + source.label + "  ·  " + String.join(", ", source.selected);
            }
            if (!extra.isEmpty()) extra = "\n\n" + tr("Morphe patches") + extra +
                    "\n" + tr("Only continue if you trust these authors. Added code runs in the player with its permissions.");
        } catch (java.io.IOException bad) { toast(bad.getMessage()); return; }
        String feature = selected == PlayerApp.PRIME && prefs.getBoolean(CopySettings.HIDE_EXTRAS, false)
                ? tr(" The paid offer filter is on.") : "";
        new AlertDialog.Builder(this).setTitle(tr("Prepare a copy of ") + selected.title + " ?")
                .setMessage(tr("Raccord reads the installed APKs, adds your settings and signs the copy on this TV.") + feature + "\n\n" +
                        tr("The name stays the same. Look for the Raccord banner. Your accounts and data stay in the original.\n\n") +
                        risk + tr(" Keep Raccord and its data to retain the signing key for future updates.") + extra)
                .setNegativeButton(tr("Cancel"), null)
                .setPositiveButton(tr("Prepare"), (dialog, id) -> {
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
            update(status, tr("Checking…"));
            for (PlayerApp p : APPS) update(tabs[p.ordinal()], p.title);
            update(alerts, tr("Update alerts"));
            update(heading, selected.title);
            update(versions, tr("Checking versions and signatures…"));
            for (TextView t : new TextView[]{action, open, automatic, store, discard}) t.setVisibility(View.GONE);
            return;
        }
        int changes = 0;
        for (PlayerState state : states) {
            if (state.updateAvailable()) changes++;
            update(tabs[state.app.ordinal()], (state.app == selected ? "●  " : "    ") + state.app.title +
                    "   ·   " + state.status());
        }
        PlayerState s = states[selected.ordinal()];
        update(extras, tr("Morphe patches") + "   ·   " + selected.title + (s.patchSet.isEmpty() ? "" : "   ●"));
        update(status, changes == 0 ? tr("On this TV") : changes + (changes > 1 ? tr(" updates") : tr(" update")));
        update(alerts, !Updates.enabled(this) ? tr("Turn on alerts") :
                Updates.allowed(this) ? tr("●   Update alerts") : tr("Notifications blocked"));
        update(heading, selected.title);
        update(versions, tr("Official version    ") + PlayerState.version(s.source) +
                tr("\nLocal copy           ") + PlayerState.version(s.installed));
        boolean mine = selected == CopyWork.app;
        boolean message = mine && !CopyWork.description().isEmpty() &&
                (stage != CopyWork.Stage.DONE || (s.own && !s.updateAvailable()));
        String help = s.available() ? s.newer() ? tr("The original changed. Rebuild the copy from the new version.") :
                s.oldPatch() ? tr("Rebuild the copy once to control it from Raccord.") :
                s.changedSelection() ? tr("Rebuild to apply your new Morphe selection.") :
                s.patchAvailable() ? tr("Rebuild to apply the latest Raccord patch. Your settings stay in place.") :
                        selected == PlayerApp.PRIME ? tr("After a switch, press Play again only if prompted. Auto-resume is in Prime offers and purchases.") :
                        tr("Wait a few seconds. The full-screen player may briefly return to details and open again.") : s.reason();
        update(note, message ? CopyWork.description() : help);
        note.setTextColor((mine && stage == CopyWork.Stage.ERROR) || !s.available() || s.oldPatch() ? WARM : ACCENT);
        automatic.setVisibility(!building && !ready && !waiting && (s.available() || s.configurable())
                && !s.oldPatch() ? View.VISIBLE : View.GONE);
        update(automatic, tr("Frame rate matching   ·   ") +
                (prefs.getBoolean(CopySettings.automatic(selected), true) ? "Auto" : tr("Off")));
        action.setVisibility((s.available() || ready || building) && !waiting && stage != CopyWork.Stage.WRITE
                ? View.VISIBLE : View.GONE);
        update(action, building ? tr("Cancel preparation") : ready ? getPackageManager().canRequestPackageInstalls() ?
                tr("Install copy") : tr("Allow installation") : s.installed == null ?
                tr("Create copy") : s.newer() ? tr("Update copy") : tr("Rebuild copy"));
        open.setVisibility(s.own && !building && !ready && !waiting ? View.VISIBLE : View.GONE);
        discard.setVisibility(ready || waiting ? View.VISIBLE : View.GONE);
        update(discard, waiting ? tr("Cancel installation") : tr("Discard prepared copy"));
        store.setVisibility(building || ready || waiting ? View.GONE : View.VISIBLE);
        update(foot, ready ? tr("Android will ask for confirmation. The original and the copy keep separate data.\n") +
                tr("You can revoke installation access in Android settings.") :
                tr("Google Play updates the original. Raccord lets you know when to rebuild a copy.\n") +
                tr("The service may refuse playback. You can still use the original."));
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
                    toast(tr("Could not open the confirmation on this TV."));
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
