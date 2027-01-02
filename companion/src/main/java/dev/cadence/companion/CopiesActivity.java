package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import android.Manifest;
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
    private PlayerApp selected;
    private PlayerState state;
    private TextView heading, versions, note, action, open, store, discard;
    private Toggle alerts;
    private CopyWork.Stage lastStage;
    private long checked;
    private int revision;
    private boolean initialFocus = true;

    static Intent intent(Context c, PlayerApp p) {
        return new Intent(c,CopiesActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(SELECT,p.original);
    }

    private boolean select(Intent i) {
        for (PlayerApp app : PlayerApp.values()) {
            if (app.original.equals(i.getStringExtra(SELECT))) {
                selected = app;
                state = null;
                initialFocus = true;
                return true;
            }
        }
        finish();
        return false;
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        if (!select(getIntent())) return;
        page(tr("Copy and updates"),51);
        CopyWork.initialize(this);
        Updates.initialize(this);
        tag(left,tr("On this TV"));
        heading = line(left,selected.title,25,48,PAPER,true);
        versions = line(left,"",16,75,MUTED,false);
        note = line(left,"",16,110,ACCENT,false);
        alerts = new Toggle(left,tr("Update alerts for this copy"),44,v -> alerts());
        tag(right,tr("Installation"));
        action = button(right,"",45,v -> act());
        open = link(right,tr("Open copy"),45,v -> Players.copy(this,selected));
        discard = button(right,"",45,v -> {
            if (selected == CopyWork.app) CopyWork.stop();
        });
        store = link(right,tr("View original on Google Play"),45,v -> Players.store(this,selected.original));
        button(right,tr("Back"),45,v -> finish());
        showState();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        if (!select(i)) return;
        showState();
        load();
    }

    private void load() {
        checked = SystemClock.elapsedRealtime();
        int token = ++revision;
        snapshots(new PlayerApp[]{selected},current -> {
            if (token != revision || current[0].app != selected) return;
            checked = SystemClock.elapsedRealtime();
            state = current[0];
            showState();
        });
    }

    private void alerts() {
        if (Updates.enabled(this,selected) && Updates.allowed(this)) {
            Updates.enable(this, selected, false);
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
            Updates.enable(this, selected, true);
            toast(tr("Raccord will tell you when this copy needs an update."));
        }
        refresh(false);
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code != ALERTS) return;
        boolean granted = results.length == 1 && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;
        Updates.enable(this, selected, granted);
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

    private boolean otherCopy() {
        return CopyWork.app != null && CopyWork.app != selected
                && (CopyWork.busy() || CopyWork.stage == CopyWork.Stage.READY);
    }

    private void act() {
        if (otherCopy()) {
            startActivity(CopiesActivity.intent(this,CopyWork.app));
            return;
        }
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
        PlayerState s = state;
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
            if (s.hasExtras() && !PatchClient.ready(this)) {
                startActivity(PatchesActivity.intent(this,selected,true));
                return;
            }
            for (PatchStore.Source source : sources) if (!source.selected.isEmpty()) {
                extra += "\n" + source.label + "  ·  " + PatchStore.selection(source,", ");
            }
            if (!extra.isEmpty()) extra = "\n\n" + tr("Morphe patches") + extra +
                    "\n" + tr("Only trust authors you know. These patches run with the player’s permissions.");
        } catch (java.io.IOException bad) { toast(bad.getMessage()); return; }
        String feature = selected == PlayerApp.PRIME && prefs.getBoolean(CopySettings.HIDE_EXTRAS, false)
                ? tr(" The paid offer filter is on.") : "";
        new TvDialog(this).setTitle(tr("Prepare a copy of ") + selected.title + " ?")
                .setMessage(tr("Raccord signs the copy on this TV. Your original stays intact.") + feature + "\n\n" +
                        tr("Look for the Raccord mark under the player logo. ") +
                        risk + tr(" Keep Raccord’s data for future updates.") + extra)
                .setNegativeButton(tr("Cancel"), null)
                .setPositiveButton(tr("Prepare"), (dialog, id) -> {
                    if (s.app != selected || otherCopy()) { refresh(true); return; }
                    CopyWork.prepare(this, s);
                    refresh(false);
                }).show();
    }

    private void refresh(boolean scan) {
        CopyWork.Stage stage = CopyWork.stage;
        if (scan || lastStage != stage || SystemClock.elapsedRealtime() - checked > 15000) load();
        showState();
    }

    private void showState() {
        lastStage = CopyWork.stage;
        boolean mine = selected == CopyWork.app;
        CopyWork.Stage stage = mine ? lastStage : CopyWork.Stage.IDLE;
        boolean building = stage == CopyWork.Stage.PREPARE || stage == CopyWork.Stage.WRITE;
        boolean ready = stage == CopyWork.Stage.READY;
        boolean waiting = stage == CopyWork.Stage.WAIT;
        if (building) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        boolean notify = Updates.enabled(this,selected);
        alerts.set(notify && Updates.allowed(this));
        update(alerts.label,notify && !Updates.allowed(this) ? tr("Notifications blocked") : tr("Update alerts for this copy"));
        update(heading,selected.title);
        PlayerState s = state;
        if (s == null) {
            update(status,tr("Checking…"));
            update(versions,tr("Checking versions and signatures…"));
            update(note,"");
            update(foot,"");
            for (TextView t : new TextView[]{action,open,store,discard}) t.setVisibility(View.GONE);
            return;
        }
        update(status,ready ? tr("Ready to install") : s.status());
        update(versions,tr("Original") + "   ·   " + PlayerState.version(s.source) +
                "\n" + tr("Copy") + "   ·   " + PlayerState.version(s.installed));
        boolean needsModule = !s.moduleAction.isEmpty() && !building && !ready && !waiting && !otherCopy();
        boolean message = !needsModule && mine && !CopyWork.description().isEmpty() &&
                (stage != CopyWork.Stage.DONE || (s.own && !s.updateAvailable()));
        String help = needsModule ? tr("Your extra patches need the matching Morphe module before you build.") :
                s.available() ? s.newer() ? tr("The original changed. Rebuild the copy from the new version.") :
                s.oldPatch() ? tr("Rebuild the copy once to control it from Raccord.") :
                s.changedSelection() ? tr("Rebuild to apply your new Morphe selection.") :
                s.patchAvailable() ? tr("Rebuild to apply the latest Raccord patch. Your settings stay in place.") :
                        selected == PlayerApp.PRIME ? tr("After a refresh rate change, press Play again only if prompted.") :
                        tr("Wait a few seconds. The full-screen player may briefly return to details and open again.") : s.reason();
        update(note, message ? CopyWork.description() : help);
        note.setTextColor(needsModule || (mine && stage == CopyWork.Stage.ERROR) || !s.available() || s.oldPatch() ? WARM : ACCENT);
        action.setVisibility((otherCopy() || s.available() || ready || building) && !waiting && stage != CopyWork.Stage.WRITE
                ? View.VISIBLE : View.GONE);
        update(action, otherCopy() ? tr("Finish copy for ") + CopyWork.app.title :
                needsModule ? s.moduleAction :
                building ? tr("Cancel preparation") : ready ? getPackageManager().canRequestPackageInstalls() ?
                tr("Install copy") : tr("Allow installation") : s.installed == null ?
                tr("Create copy") : s.newer() ? tr("Update copy") : tr("Rebuild copy"));
        open.setVisibility(s.own && !building && !ready && !waiting ? View.VISIBLE : View.GONE);
        discard.setVisibility(ready || waiting ? View.VISIBLE : View.GONE);
        update(discard, waiting ? tr("Cancel installation") : tr("Discard prepared copy"));
        store.setVisibility(building || ready || waiting ? View.GONE : View.VISIBLE);
        if (initialFocus && !building && !waiting) {
            initialFocus = false;
            (action.getVisibility() == View.VISIBLE ? action : store).requestFocus();
        }
        update(foot, ready ? tr("Android will ask for confirmation. The original and the copy keep separate data.\n") +
                tr("You can revoke installation access in Android settings.") :
                tr("Google Play updates the original. Rebuild here to update this copy.\n") +
                tr("The service may refuse playback. You can still use the original."));
    }

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            CopyWork.Stage stage = CopyWork.stage;
            if (lastStage != stage || SystemClock.elapsedRealtime() - checked > 15000) {
                refresh(false);
            } else if (selected == CopyWork.app && (stage == CopyWork.Stage.PREPARE || stage == CopyWork.Stage.WRITE)) {
                update(note, CopyWork.description());
            }
            Intent pending = selected == CopyWork.app ? CopyWork.takeConfirmation() : null;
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
        if (selected == null) return;
        boolean fromSettings = selected == CopyWork.app && CopyWork.returningFromSettings();
        if (Updates.enabled(this)) Updates.checkLater(this);
        refresh(true);
        if ((fromSettings || selected == CopyWork.app && CopyWork.stage == CopyWork.Stage.READY) && action.isShown()) action.requestFocus();
        ticker.run();
    }

    @Override public void onPause() {
        revision++;
        ui.removeCallbacks(ticker);
        super.onPause();
    }
}
