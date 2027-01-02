package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import android.content.Intent;
import dev.cadence.copy.PlayerApp;
import android.os.Bundle;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.CharacterStyle;
import android.text.style.RelativeSizeSpan;
import android.text.TextPaint;
import android.view.Display;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import dev.cadence.android.DisplayModes;
import dev.cadence.core.Rates.Mode;

import java.util.ArrayList;
import java.util.TreeSet;

/** Every player has one entry point. Global controls apply to official players only. */
public final class Dashboard extends ObserverPage {
    private TextView current, details, automatic, observe, updateButton;
    private HomeRow indicator;
    private Toggle boot;
    private final TextView[] targets = new TextView[Targets.IDS.length];
    private final PlayerState[] states = new PlayerState[Targets.IDS.length];

    static String hz(double value) {
        return RateText.hz(value);
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        page("Raccord", 50);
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
        tag(left, tr("Apps"));
        for (int i = 0; i < targets.length; i++) {
            final int ix = i;
            TextView target = button(left, Targets.NAMES[i], 75,
                    v -> startActivity(PlayerActivity.intent(this, ix)));
            target.setSingleLine(false);
            target.setMaxLines(2);
            target.setLineSpacing(dp(3),1f);
            HomeRow.attach(this, target, i).active(true);
            targets[i] = target;
        }
        TextView preferences = link(left, tr("Settings and updates"), 44, v -> settings());

        tag(right, tr("Display"));
        current = line(right, "", 36, 45, PAPER, true);
        details = line(right, "", 14, 46, MUTED, false);
        details.setMaxLines(2);
        tag(right, tr("Official apps"));
        automatic = button(right, "", 42, v -> choose(true));
        observe = button(right, "", 42, v -> choose(false));
        boot = new Toggle(right, tr("Start at boot"), 42, v -> {
            prefs.edit().putBoolean("boot", !prefs.getBoolean("boot", false)).apply();
            refresh();
        });
        TextView setup = link(right, tr("ADB setup and permissions"), 42, v -> guide(true));

        // The second column starts lower. Keep a round trip with the D-pad predictable.
        across(targets[0], automatic);
        across(targets[1], observe);
        across(targets[2], boot.label);
        across(preferences, setup);
        targets[0].requestFocus();
    }

    private static void across(View left, View right) {
        left.setId(View.generateViewId());
        right.setId(View.generateViewId());
        left.setNextFocusRightId(right.getId());
        right.setNextFocusLeftId(left.getId());
    }

    private void settings() {
        startActivity(new Intent(this, SettingsActivity.class));
    }

    private void player(int index) {
        String title = Targets.NAMES[index];
        PlayerState s = states[index];
        String line = tr("Official app");
        if (s != null && CopyWork.app == s.app && CopyWork.busy()) line = tr("Preparing copy…");
        else if (s != null && CopyWork.app == s.app && CopyWork.stage == CopyWork.Stage.READY)
            line = tr("Ready to install");
        else if (s != null && (s.updateAvailable() || s.own)) line = tr("Copy") + "   ·   " + s.status();
        else if (index != 1) line = tr("Official app and patches");
        if (!prefs.getBoolean(Targets.IDS[index], true)) line += tr("   ·   Tracking off");
        String text = title + "\n" + line;
        if (!TextUtils.equals(targets[index].getText(), text)) {
            SpannableString label = new SpannableString(text);
            label.setSpan(new RelativeSizeSpan(.84f), title.length() + 1, text.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            label.setSpan(new CharacterStyle() {
                @Override public void updateDrawState(TextPaint paint) {
                    if (!targets[index].hasFocus()) paint.setColor(MUTED);
                    paint.setFakeBoldText(false);
                    paint.setTypeface(android.graphics.Typeface.DEFAULT);
                }
            }, title.length() + 1, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            targets[index].setText(label);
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
        for (int i = 0; i < targets.length; i++) player(i);
        indicator.active(SyncService.running);
        boot.set(prefs.getBoolean("boot", false));
        String last = SyncService.report.text();
        update(foot, !last.isEmpty() ? last :
                tr("Choose an app to open it or configure its patches. For official apps, set up ADB once.\n") +
                tr("A patched copy works without ADB. The original stays installed."));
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
        snapshots(PlayerApp.values(), values -> {
            for (PlayerState s : values) {
                int i = Targets.index(s.app.original);
                if (i >= 0) states[i] = s;
            }
            refresh();
        });
        ticker.run();
    }

    @Override public void onPause() {
        ui.removeCallbacks(ticker);
        super.onPause();
    }
}
