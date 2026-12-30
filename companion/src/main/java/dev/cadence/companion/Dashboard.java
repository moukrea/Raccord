package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import android.app.AlertDialog;
import android.content.Intent;
import dev.cadence.copy.PlayerApp;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Display;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import dev.cadence.android.DisplayModes;
import dev.cadence.core.Rates.Mode;

import java.util.ArrayList;
import java.util.TreeSet;

/** Home for the two automatic paths. No per-app FPS settings. */
public final class Dashboard extends TvPage {
    private static final int GUIDE = 101;
    private TextView current, details, automatic, observe, boot, copies, updateButton;
    private HomeRow indicator, bootSwitch;
    private final HomeRow[] marks = new HomeRow[Targets.IDS.length];
    private final TextView[] targets = new TextView[Targets.IDS.length];

    static String hz(double value) {
        return RateText.hz(value);
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        page("Raccord", 53);
        indicator = HomeRow.attach(this, status, HomeRow.STATUS);
        updateButton = button(head, tr("Update"), 36, v -> settings());
        LinearLayout.LayoutParams slot = new LinearLayout.LayoutParams(dp(188), dp(36));
        slot.leftMargin = dp(18);
        updateButton.setLayoutParams(slot);
        updateButton.setGravity(android.view.Gravity.CENTER);
        updateButton.setVisibility(View.GONE);
        CopyWork.initialize(this);
        Updates.initialize(this);
        AppUpdate.schedule(this);
        tag(left, tr("Display"));
        current = line(left, "", 43, 58, PAPER, true);
        details = line(left, "", 15, 51, MUTED, false);
        details.setMaxLines(3);
        automatic = button(left, "", 43, v -> choose(true));
        observe = button(left, "", 43, v -> choose(false));
        copies = button(left, tr("Patched copies"), 49,
                v -> startActivity(CopiesActivity.intent(this, null)));
        button(left, tr("Prime Video   ·   Offers and purchases"), 43,
                v -> startActivity(PrimeActivity.intent(this)));
        tag(right, tr("Official apps"));
        for (int i = 0; i < targets.length; i++) {
            final int ix = i;
            targets[i] = button(right, Targets.NAMES[i], 44, v -> player(ix));
            marks[i] = HomeRow.attach(this, targets[i], i);
        }
        boot = button(right, "", 44, v -> toggle("boot", false));
        bootSwitch = HomeRow.attach(this, boot, HomeRow.SWITCH);
        HomeRow.attach(this, button(right, tr("ADB setup and permissions"), 44, v -> guide(true)), HomeRow.ARROW);
        HomeRow.attach(this, button(right, tr("Settings and updates"), 44, v -> settings()), HomeRow.ARROW);
        automatic.requestFocus();
    }

    private void settings() {
        startActivity(new Intent(this, SettingsActivity.class));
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
        actions.add(installed ? tr("Open ") + title : tr("View on Google Play"));
        actions.add(watch ? tr("Stop watching this app") : tr("Watch this app"));
        if (app != null) {
            actions.add(tr("Manage patched copy"));
            if (app == PlayerApp.PRIME) actions.add(tr("Offers and purchases"));
        }
        new AlertDialog.Builder(this).setTitle(title + tr("   ·   Official app"))
                .setItems(actions.toArray(new String[0]), (dialog, choice) -> {
                    if (choice == 0) Players.official(this, id);
                    else if (choice == 1) toggle(id, true);
                    else if (choice == 2) startActivity(CopiesActivity.intent(this, app));
                    else if (choice == 3) startActivity(PrimeActivity.intent(this));
                }).setNegativeButton(tr("Back"), null).show();
    }

    private void toggle(String key, boolean def) {
        prefs.edit().putBoolean(key, !prefs.getBoolean(key, def)).apply();
        refresh();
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
            toast(tr("Choose at least one official app."));
            return;
        }
        prefs.edit().putBoolean("enabled", true).putBoolean("automatic", auto).apply();
        try {
            startForegroundService(new Intent(this, SyncService.class));
        } catch (RuntimeException e) {
            prefs.edit().putBoolean("enabled", false).apply();
            toast(tr("Android could not start the service."));
        }
    }

    private void refresh() {
        boolean newer = AppUpdate.available(this);
        updateButton.setVisibility(newer ? View.VISIBLE : View.GONE);
        if (newer) update(updateButton, tr("Update") + "  " + AppUpdate.version(this));
        Display d = getWindowManager().getDefaultDisplay();
        Mode now = DisplayModes.of(d.getMode());
        TreeSet<Double> rates = new TreeSet<>();
        for (Mode m : DisplayModes.list(d)) {
            if (m.width == now.width && m.height == now.height) rates.add(m.hz);
        }
        ArrayList<String> labels = new ArrayList<>();
        for (double rate : rates) labels.add(hz(rate));
        update(current, hz(now.hz) + " Hz");
        String list = labels.size() > 1 ? String.join("  ·  ", labels) + " Hz" : tr("Only one refresh rate available");
        update(details, now.width + " × " + now.height + " px\n" + list);
        boolean auto = prefs.getBoolean("automatic", false);
        boolean ready = SyncService.canObserve(this) && Settings.canDrawOverlays(this);
        update(status, (SyncService.running ? (auto ? "Auto   ·   " : tr("Observe   ·   ")) : "") + (SyncService.running ? SyncService.status : tr("Stopped")));
        update(automatic, SyncService.running && auto ? tr("Stop matching") :
                ready ? tr("Match frame rate") : tr("Set up frame rate matching"));
        update(observe, SyncService.running && !auto ? tr("Stop observing") : tr("Observe without switching"));
        for (int i = 0; i < targets.length; i++) {
            marks[i].active(prefs.getBoolean(Targets.IDS[i], true));
            describe(targets[i], Targets.NAMES[i] + tr(", tracking ")
                    + (prefs.getBoolean(Targets.IDS[i], true) ? tr("on") : tr("off")));
        }
        indicator.active(SyncService.running);
        bootSwitch.active(prefs.getBoolean("boot", false));
        update(boot, tr("Start at boot"));
        describe(boot, tr("Start at boot, ") + (prefs.getBoolean("boot", false) ? tr("yes") : tr("no")));
        update(copies, CopyWork.busy() ? tr("Patched copies   ·   In progress") :
                CopyWork.stage == CopyWork.Stage.READY ? tr("Patched copies   ·   Ready to install") :
                tr("Patched copies   ·   No ADB"));
        String last = SyncService.report.text();
        update(foot, !last.isEmpty() ? last :
                tr("Raccord follows each video and releases its display preference when playback stops.\n") +
                (ready ? tr("Your screen may briefly go black when it changes refresh rate.")
                        : tr("Set up ADB once for the official apps. Copies are optional.")));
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
        AppUpdate.check(this, false);
        ticker.run();
    }

    @Override public void onPause() {
        ui.removeCallbacks(ticker);
        super.onPause();
    }
}
