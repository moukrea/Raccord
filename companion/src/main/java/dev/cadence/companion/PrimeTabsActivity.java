package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import android.os.Bundle;
import android.widget.TextView;

import java.util.ArrayList;
import dev.cadence.core.PrimeTabs;

/** Explicit start-page choice before hiding Home or the current start page. */
public final class PrimeTabsActivity extends TvPage {
    private final Toggle[] buttons = new Toggle[PrimeTabs.COUNT];
    private TextView start, tip;
    private String[] names;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        page(tr("Prime Video   ·   Top menu"), 53);
        names = new String[]{tr("Home"), tr("Movies"), tr("TV shows"), tr("Sports"), tr("Live TV"),
                "Prime", tr("Subscriptions")};
        tag(left, tr("Choose a tab to show or hide"));
        for (int i = 0; i < buttons.length; i++) {
            final int tab = i;
            buttons[i] = new Toggle(left, names[i], 38, v -> toggle(tab));
        }
        tag(right, tr("Opening the copy"));
        start = link(right, "", 46, v -> {
            PrimeTabs tabs = settings();
            if (tabs.visible(PrimeTabs.HOME)) toast(tr("Hide Home first to choose another start page."));
            // A filter can hide Subscriptions temporarily. A start-page change
            // must preserve the viewer's independent choice for that tab.
            else choose(prefs.getInt(CopySettings.HIDDEN, 0), false);
        });
        tip = line(right, "", 16, 97, MUTED, false);
        line(right, tr("The extra offers filter hides Subscriptions and Store. Turn it off to choose Subscriptions separately."),
                15, 93, MUTED, false);
        button(right, tr("Restore all tabs"), 43, v -> save(0, PrimeTabs.HOME));
        button(right, tr("Back"), 43, v -> finish());
        update(foot, tr("Changes apply when you reopen the copy. The top bar needs a supported layout. Back always works."));
        refresh();
        buttons[0].label.requestFocus();
    }

    private boolean filtered() { return prefs.getBoolean(CopySettings.HIDE_EXTRAS, false); }

    private PrimeTabs settings() {
        return new PrimeTabs(filtered(), prefs.getInt(CopySettings.HIDDEN, 0), prefs.getInt(CopySettings.START, 0));
    }

    private void save(int hidden, int first) {
        prefs.edit().putInt(CopySettings.HIDDEN, hidden).putInt(CopySettings.START, first).apply();
        refresh();
    }

    private void refresh() {
        PrimeTabs t = settings();
        update(status, t.filter ? tr("Extra offers filter on") : tr("Extra offers filter off"));
        for (int i = 0; i < names.length; i++) {
            boolean locked = t.filter && i == PrimeTabs.SUBSCRIPTIONS;
            update(buttons[i].label,names[i] + (locked ? "   ·   " + tr("Hidden by filter") : ""));
            buttons[i].set(t.visible(i));
        }
        update(start, tr("Start page   ·   ") + names[t.start]);
        update(tip, t.visible(PrimeTabs.HOME)
                ? tr("To open directly on Movies or Prime, hide Home and choose your start page.")
                : tr("Select Start page to change it. Keep at least one tab visible."));
    }

    private void toggle(int tab) {
        PrimeTabs t = settings();
        if (tab == PrimeTabs.SUBSCRIPTIONS && t.filter) {
            toast(tr("Turn off the extra offers filter to show this tab."));
            return;
        }
        int hidden = prefs.getInt(CopySettings.HIDDEN, 0) ^ (1 << tab);
        if (t.visible(tab) && (t.hidden | (1 << tab)) == PrimeTabs.ALL) {
            toast(tr("Keep at least one tab visible."));
            return;
        }
        if (t.needsChoice(tab)) choose(hidden, true);
        else save(hidden, tab == PrimeTabs.HOME ? PrimeTabs.HOME : t.start);
    }

    private void choose(int mask, boolean hiding) {
        PrimeTabs choices = new PrimeTabs(filtered(), mask, -1);
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Integer> indices = new ArrayList<>();
        for (int i = 0; i < names.length; i++) {
            if (choices.visible(i)) { labels.add(names[i]); indices.add(i); }
        }
        new TvDialog(this).setTitle(hiding ? tr("Which page should open instead?") : tr("Choose the start page"))
                .setSingleChoiceItems(labels.toArray(new String[0]), hiding ? -1 : indices.indexOf(settings().start),
                        (d, i) -> save(mask, indices.get(i)))
                .setNegativeButton(tr("Cancel"), null).show();
    }
}
