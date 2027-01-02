package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import dev.cadence.copy.PlayerApp;
import dev.cadence.core.PrimeTabs;

/** One service per page. Official-app tracking and local-copy controls are independent. */
public final class PlayerActivity extends ObserverPage {
    private static final PlayerApp PRIME = PlayerApp.PRIME;
    private String original;
    private PlayerApp app;
    private PlayerState state;
    private Toggle watch, matching, filter, resume;
    private TextView official, manage, launch, note, sources, service;
    private CopyWork.Stage lastStage;

    static Intent intent(Context context, int index) {
        return new Intent(context, PlayerActivity.class).putExtra("index",index);
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        int index = getIntent().getIntExtra("index",-1);
        if (index < 0 || index >= Targets.IDS.length) { finish(); return; }
        original = Targets.IDS[index];
        for (PlayerApp p : PlayerApp.values()) if (p.original.equals(original)) app = p;
        page(Targets.NAMES[index],50);
        tag(left,tr("Official app"));
        official = link(left,"",39,v -> Players.official(this,original));
        watch = new Toggle(left,tr("Include in automatic tracking"),39,v -> {
            prefs.edit().putBoolean(original,!prefs.getBoolean(original,true)).apply();
            refresh();
        });
        link(left,tr("ADB setup and permissions"),39,v -> guide(true));
        if (app == null) {
            netflix();
        } else {
            CopyWork.initialize(this);
            line(left,"",1,11,MUTED,false);
            tag(left,tr("Patched copy   ·   No ADB"));
            manage = link(left,tr("Manage copy"),39,v -> startActivity(CopiesActivity.intent(this,app)));
            launch = link(left,tr("Open copy"),39,v -> Players.copy(this,app));
            launch.setVisibility(View.GONE);
            note = line(left,"",14,62,MUTED,false);
            note.setMaxLines(3);
            tag(right,tr("Built-in patches for the copy"));
            matching = new Toggle(right,tr("Frame rate matching"),39,v -> {
                String key = CopySettings.automatic(app);
                prefs.edit().putBoolean(key,!prefs.getBoolean(key,true)).apply();
                refresh();
            });
            if (app == PRIME) {
                resume = new Toggle(right,tr("Auto-resume after switch"),39,v -> toggleResume());
                filter = new Toggle(right,tr("Hide extra offers"),39,v -> toggle());
                link(right,tr("Tabs and start page"),41,
                        v -> startActivity(new Intent(this, PrimeTabsActivity.class)));
            } else {
                line(right,tr("The copy can match the display when you start a full-screen video. It leaves previews alone."),
                        16,83,MUTED,false);
            }
            line(right,"",1,14,MUTED,false);
            tag(right,app == PRIME ? tr("Sources and purchase protection") : tr("Optional patches"));
            sources = link(right,tr("Morphe sources and patches"),39,v -> {
                if (CopyWork.busy() || CopyWork.stage == CopyWork.Stage.READY) {
                    toast(tr("Finish or cancel the current copy before changing sources."));
                    return;
                }
                startActivity(PatchesActivity.intent(this,app,state != null && !state.moduleAction.isEmpty()));
            });
            if (app == PRIME) {
                link(right,tr("Set up the Amazon PIN"),39,v -> startActivity(new Intent(this,PinActivity.class)));
            }
        }
        official.requestFocus();
    }

    private void netflix() {
        tag(right,tr("Frame rate matching"));
        line(right,tr("Netflix uses the official app"),21,50,PAPER,true);
        line(right,tr("Set up ADB once, enable tracking for Netflix and start matching. Raccord checks the video timing while you watch."),
                16,96,MUTED,false);
        service = button(right,"",44,v -> {
            if (!prefs.getBoolean(original,true) && !matchingActive()) {
                watch.label.requestFocus();
                toast(tr("Enable tracking for Netflix first."));
            } else choose(true);
        });
        line(right,tr("Matching also applies to the other official apps you selected."),15,71,MUTED,false);
        update(foot,tr("Netflix has no copy or Morphe options. You can turn off tracking for Netflix at any time."));
    }

    private boolean matchingActive() {
        return SyncService.running && prefs.getBoolean("automatic",false);
    }

    private boolean enabled() {
        return prefs.getBoolean(CopySettings.HIDE_EXTRAS, false);
    }

    private boolean resumeEnabled() {
        return prefs.getBoolean(CopySettings.RESUME, false);
    }

    private void toggleResume() {
        if (resumeEnabled()) {
            prefs.edit().remove(CopySettings.RESUME).apply();
            refresh();
            return;
        }
        if (!prefs.getBoolean(CopySettings.automatic(PRIME), true)) {
            toast(tr("Turn on frame rate matching for this copy first."));
            return;
        }
        new TvDialog(this)
                .setTitle(tr("Resume automatically after a switch?"))
                .setMessage(tr("Experimental. Wait for the white ▶ button above the blue Prime check. Press OK once. After a switch, the copy can repeat OK once if the title, button and inclusion label still match.\n\n")
                        + tr("Only the menu is checked on this TV. No image is saved or sent. Use an arrow to cancel. If unsure, Raccord waits for you.\n\n")
                        + tr("A visual check can be wrong. Set up Amazon purchase restrictions before enabling this option."))
                .setNegativeButton(tr("Cancel"), null)
                .setPositiveButton(tr("Enable"), (dialog, id) -> {
                    prefs.edit().putBoolean(CopySettings.RESUME, true).apply();
                    refresh();
                }).show();
    }

    private void toggle() {
        if (enabled()) {
            prefs.edit().putBoolean(CopySettings.HIDE_EXTRAS, false).apply();
            refresh();
            return;
        }
        new TvDialog(this).setTitle(tr("Hide extra offers in the copy?"))
                .setMessage(tr("Hide Subscriptions, Store, channel shortcuts (even free ones) and recognised offers in menus and search. ") +
                        tr("Use the arrows to move between the remaining titles.\n\n") +
                        tr("Raccord reads the menu on this TV. It saves and sends no images. ") +
                        tr("Videos and the official app stay unchanged.\n\n") +
                        tr("Some offers remain accessible. Set up an Amazon PIN and purchase restrictions."))
                .setNegativeButton(tr("Cancel"), null)
                .setPositiveButton(tr("Enable"), (dialog, id) -> {
                    int hidden = prefs.getInt(CopySettings.HIDDEN, 0);
                    if ((hidden | (1 << PrimeTabs.SUBSCRIPTIONS)) == PrimeTabs.ALL) {
                        hidden &= ~(1 << PrimeTabs.PRIME);
                    }
                    prefs.edit().putBoolean(CopySettings.HIDE_EXTRAS, true)
                            .putInt(CopySettings.HIDDEN, hidden).apply();
                    refresh();
                }).show();
    }

    private void refresh() {
        boolean tracked = prefs.getBoolean(original,true);
        watch.set(tracked);
        update(official,Players.present(this,original) ? tr("Open original") : tr("View on Google Play"));
        if (app == null) {
            boolean active = matchingActive();
            update(status,!tracked ? tr("Tracking off") : !SyncService.running ? tr("Stopped")
                    : active ? tr("Matching") : tr("Observing"));
            update(service, active ? tr("Stop matching") : tr("Match frame rate"));
            return;
        }

        boolean auto = prefs.getBoolean(CopySettings.automatic(app),true);
        matching.set(auto);
        if (app == PRIME) {
            filter.set(enabled());
            resume.set(resumeEnabled() && auto);
            update(resume.label,!auto && resumeEnabled() ? tr("Auto-resume   ·   Paused") : tr("Auto-resume after switch"));
        }
        PlayerState s = state;
        lastStage = CopyWork.stage;
        boolean preparing = app == CopyWork.app && CopyWork.busy();
        boolean ready = app == CopyWork.app && lastStage == CopyWork.Stage.READY;
        boolean needsModule = s != null && !s.moduleAction.isEmpty() &&
                !CopyWork.busy() && lastStage != CopyWork.Stage.READY;
        update(status,preparing ? tr("Preparing copy…") : ready ? tr("Ready to install")
                : s == null ? tr("Checking…") : s.status());
        update(manage,preparing || ready ? tr("Continue installation") : s == null || !s.available() ?
                tr("Manage copy") : s.updateAvailable() ? tr("Update copy") :
                s.own ? tr("Manage copy and updates") : tr("Create copy"));
        launch.setVisibility(s != null && s.own && !preparing && !ready ? View.VISIBLE : View.GONE);
        update(note,s == null ? tr("Checking versions and signatures…") :
                needsModule ? tr("Your extra patches need the matching Morphe module before you build.") :
                s.updateAvailable() ? tr("Rebuild this copy to apply the latest patches.") :
                s.currentPatch() ? tr("Reopen the copy to apply your settings.") :
                s.available() ? tr("Create the copy to use these patches.") : s.reason());
        note.setTextColor(needsModule || s != null && (!s.available() || s.updateAvailable()) ? WARM : MUTED);
        update(sources,needsModule ? s.moduleAction : s != null && s.hasExtras() ?
                tr("Morphe sources   ·   Selection saved") : tr("Morphe sources and patches"));
        update(foot,app == PRIME ?
                tr("The filter can miss an offer or hide an included title. Purchases remain possible.\n") +
                tr("Turn on Amazon purchase restrictions to prevent accidental charges.") :
                tr("The copy and original keep separate accounts and data. A service may refuse playback in a copy."));
    }

    private void load() {
        if (app == null) return;
        snapshots(new PlayerApp[]{app},values -> {
            state = values[0];
            refresh();
        });
    }

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (app == null || lastStage != CopyWork.stage) {
                refresh();
                load();
            }
            ui.postDelayed(this,850);
        }
    };

    @Override public void onResume() {
        super.onResume();
        if (original == null) return;
        refresh();
        load();
        ui.postDelayed(ticker,850);
    }

    @Override public void onPause() {
        ui.removeCallbacks(ticker);
        super.onPause();
    }
}
