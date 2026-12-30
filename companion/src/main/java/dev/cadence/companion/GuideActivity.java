package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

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
        page(tr("ADB setup"), 67);
        heading = line(left, "", 24, 44, PAPER, true);
        body = line(left, "", 17, 139, MUTED, false);
        commands = line(left, "", 13, 135, ACCENT, false);
        commands.setTypeface(Typeface.MONOSPACE);
        commands.setTextIsSelectable(false);
        tag(right, tr("Permissions on this TV"));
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
            toast(tr("DUMP is still missing. Check the ADB serial and accept the connection on your TV."));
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
            catch (RuntimeException unavailable) { toast(tr("Open TV settings with your remote.")); }
        }
    }

    private void pageContent() {
        commands.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, dp(step == 2 ? 12 : 13));
        commands.setTextScaleX(step == 2 ? 0.94f : 1f);
        update(status, tr("Step ") + (step + 1) + tr(" of 3"));
        update(back, step == 0 ? tr("Back to home") : tr("Previous step"));
        settings.setVisibility(step == 2 && !automatic ? View.GONE : View.VISIBLE);
        if (step == 0) {
            update(heading, tr("Prepare your TV and computer"));
            update(body, tr("On the TV, open Settings › System or Device preferences › About. Press Build seven times.\n\nIn Developer options, enable USB or network debugging. Use a private network you trust."));
            update(commands, automatic ? tr("Unzip the Raccord download on your computer.\nOpen Start.html and install Platform-Tools.\n\nGuided setup\nWindows   .\\setup-tv.ps1\nMac/Linux bash setup-tv.sh --guide") :
                    tr("Install Android SDK Platform-Tools on your computer.\nOpen a terminal in the folder containing adb.\n\nOn Windows, use .\\adb.exe.\nObservation only needs DUMP."));
            update(settings, tr("TV settings"));
        } else if (step == 1) {
            update(heading, tr("Connect your computer"));
            update(body, tr("Use a data cable if your TV supports USB debugging. For a network connection, note the IP address and port. If you see a pairing code, use the pairing port before the connection port.\n\nApprove your computer on the TV."));
            update(commands, tr("adb pair IP:PAIRING_PORT     (if prompted)\nadb connect IP:PORT          (network)\nadb devices\n\nKeep the TV serial marked “device”."));
            update(settings, tr("Developer options"));
        } else {
            update(heading, tr("Allow detection") + (automatic ? tr(" and matching") : ""));
            update(body, tr("Replace ID with the serial from adb devices.\nUse the script for your system. If you already ran the installer, check the permissions on the right.\n\nYou can also use the adb commands below."));
            update(commands, "bash setup-tv.sh ID " + (automatic ? "--auto" : "--observe") +
                    "\nWindows   .\\setup-tv.ps1 -Serial ID -Mode " + (automatic ? "auto" : "observe") + "\n\n" +
                    "adb -s ID shell pm grant dev.cadence.companion android.permission.DUMP" +
                    (automatic ? "\nadb -s ID shell appops set dev.cadence.companion SYSTEM_ALERT_WINDOW allow" : ""));
            update(settings, tr("Overlay permission"));
        }
        update(foot, tr("DUMP allows access to Android diagnostics. Raccord reads frame timing on this TV.\n") +
                (step == 2 ? tr("Turn debugging off afterwards. To revoke access, run bash setup-tv.sh ID --revoke.")
                        : tr("A one-pixel overlay requests a refresh rate. Timing data stays on this TV.")));
        refresh();
    }

    private void refresh() {
        boolean diagnostics = SyncService.canObserve(this);
        boolean draws = Settings.canDrawOverlays(this);
        update(dump, (diagnostics ? "●   " : "○   ") + tr("DUMP diagnostics"));
        dump.setTextColor(diagnostics ? ACCENT : MUTED);
        update(overlay, automatic ? (draws ? "●   " : "○   ") + tr("Display overlay") : tr("Overlay optional"));
        overlay.setTextColor(draws && automatic ? ACCENT : MUTED);
        boolean done = ready();
        if (done && !wasReady && step != 2) {
            wasReady = true;
            step = 2;
            pageContent();
            return;
        }
        wasReady = done;
        update(next, step < 2 ? tr("Continue") : done ? (automatic ? tr("Start matching") : tr("Start observing")) :
                automatic && diagnostics ? tr("Allow display overlay") : tr("Check permissions"));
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
