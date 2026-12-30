package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The TV shows local permissions. Only the computer initiates an ADB connection. */
public final class GuideActivity extends TvPage {
    private static final int CHECK = 3;
    private int step;
    private boolean automatic, wasReady;
    private TextView heading, body, tip, dump, overlay, next, back, settings;
    private View link;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        automatic = getIntent().getBooleanExtra("automatic", true);
        page(automatic ? tr("Set up frame rate matching") : tr("Observe without switching"), 61);
        heading = line(left, "", 23, 45, PAPER, true);
        body = line(left, "", 17, 180, PAPER, false);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        link = row;
        left.addView(row, LinearLayout.LayoutParams.MATCH_PARENT, dp(159));
        ImageView code = new ImageView(this);
        code.setContentDescription(tr("Scan to open the setup guide on your phone."));
        code.setImageResource(getResources().getIdentifier("setup_guide", "drawable", getPackageName()));
        row.addView(code, dp(151), dp(151));
        TextView address = text(tr("On your computer, open") + "\n\nmoukrea.github.io/Raccord/\n" +
                tr("Choose “Installation”."), 16, ACCENT, true);
        address.setPadding(dp(18), 0, 0, 0);
        row.addView(address, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1));
        tip = line(left, "", 16, 97, ACCENT, true);
        tag(right, tr("Permissions on this TV"));
        dump = line(right, "", 16, 34, PAPER, true);
        overlay = line(right, "", 16, 34, PAPER, true);
        next = button(right, "", 47, v -> advance());
        back = button(right, "", 47, v -> previous());
        settings = button(right, "", 47, v -> openSettings());
        step = SyncService.canObserve(this) ? CHECK : 0;
        if (b != null) step = b.getInt("step", step);
        pageContent();
        next.requestFocus();
    }

    private boolean ready() {
        return SyncService.canObserve(this) && (!automatic || Settings.canDrawOverlays(this));
    }

    private void advance() {
        if (step < CHECK) {
            step++;
            pageContent();
        } else if (ready()) {
            setResult(RESULT_OK, new Intent().putExtra("automatic", automatic));
            finish();
        } else if (automatic && SyncService.canObserve(this)) {
            openSettings();
        } else {
            toast(tr("Still waiting. Allow this computer on the TV, then press R in the installer to refresh the list."));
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
            if (step == CHECK && automatic && SyncService.canObserve(this) && !Settings.canDrawOverlays(this)) {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            } else {
                startActivity(new Intent(step < 2 ? Settings.ACTION_SETTINGS : Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
            }
        } catch (RuntimeException problem) {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            catch (RuntimeException unavailable) { toast(tr("Open TV settings with your remote.")); }
        }
    }

    private void pageContent() {
        update(status, tr("Step ") + (step + 1) + tr(" of 4"));
        update(back, step == 0 ? tr("Back to home") : tr("Previous step"));
        link.setVisibility(step == 0 ? View.VISIBLE : View.GONE);
        body.getLayoutParams().height = dp(step == 0 ? 121 : 190);
        tip.setVisibility(step == 0 ? View.GONE : View.VISIBLE);
        if (step == 0) {
            update(heading, tr("Keep your computer nearby"));
            update(body, tr("You’ll need it once to give Raccord access to video timing in the official apps. Open the guide on your computer. The QR code is for reading along on your phone."));
            update(settings, tr("TV settings"));
        } else if (step == 1) {
            update(heading, tr("Find the hidden TV menu"));
            update(body, tr("1    Choose TV settings on the right. Open System or Device Preferences, then About.\n\n2    Highlight Build or Android TV OS build. Press OK seven times until the TV says you’re a developer."));
            update(tip, tr("Press Back once. Find Developer options in the previous menu. It may be near the bottom."));
            update(settings, tr("TV settings"));
        } else if (step == 2) {
            update(heading, tr("Which switch do you see?"));
            update(body, tr("1    Network debugging (SHIELD). Turn it on and note the address below the switch.\n\n2    Wireless debugging. Open it and choose Pair device with pairing code.\n\n3    USB debugging. Check your TV supports a data cable to a computer first."));
            update(tip, tr("Follow the matching number on the computer. With a code, use the address in the code box first, then the one on the main screen."));
            update(settings, tr("Developer options"));
        }
        update(foot, step == 0 ? (automatic ?
                tr("Choose your computer in the guide, start the installer and select 1 for automatic matching.") :
                tr("Choose your computer in the guide, start the installer and select 2 to measure without switching.")) :
                step == 1 ? tr("Already a developer? You can go straight to Developer options.") :
                step == 2 ? tr("Only use your own trusted home network. Never share your pairing code.") :
                tr("DUMP gives broad diagnostic access. Raccord reads frame timing locally.") +
                        (automatic ? tr(" A one-pixel overlay requests a refresh rate.") : ""));
        refresh();
    }

    private void refresh() {
        boolean diagnostics = SyncService.canObserve(this);
        boolean draws = Settings.canDrawOverlays(this);
        update(dump, (diagnostics ? "●   " : "○   ") + tr("Read video timing"));
        dump.setTextColor(diagnostics ? ACCENT : MUTED);
        update(overlay, automatic ? (draws ? "●   " : "○   ") + tr("Display over apps") : tr("Overlay optional"));
        overlay.setTextColor(draws && automatic ? ACCENT : MUTED);
        boolean done = diagnostics && (!automatic || draws);
        if (done && !wasReady && step != CHECK) {
            step = CHECK;
            pageContent();
            next.requestFocus();
            return;
        }
        wasReady = done;
        if (step == CHECK) {
            if (done) {
                update(heading, tr("You’re ready"));
                update(body, automatic ? tr("Turn off debugging and return here. Start matching, then play a film in the official app. The TV may briefly go black when it changes refresh rate.") :
                        tr("Turn off debugging and return here. Start observing, play a film for a minute, then reopen Raccord and check Last reading."));
                update(tip, tr("You can disconnect the computer. To remove the permissions later, choose 4 in the installer."));
            } else if (diagnostics) {
                update(heading, tr("One permission left"));
                update(body, tr("Select Allow display overlay. Find Raccord in the list and turn on the switch. Press Back to return here."));
                update(tip, tr("A transparent window one pixel wide asks Android to match the video."));
            } else {
                update(heading, tr("Check the permissions"));
                update(body, tr("If the TV asks, allow only the computer you just connected. Select your TV by number on the computer and confirm.\n\nRaccord may close during the update. Open it again from Apps."));
                update(tip, tr("Once the permissions are ready, turn off debugging. The permissions stay in place. Choose 4 in the installer to remove them."));
            }
            update(settings, automatic && diagnostics && !draws ? tr("Overlay permission") : tr("Developer options"));
        }
        update(next, step < CHECK ? tr("Continue") : done ? (automatic ? tr("Start matching") : tr("Start observing")) :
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
