package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

import dev.cadence.copy.PlayerApp;

/** Do not imply that filtering some offers has enabled the account's purchase restrictions. */
public final class PrimeActivity extends TvPage {
    private static final PlayerApp PRIME = PlayerApp.PRIME;
    private TextView filter, copy, note, official;
    private PlayerState state;

    static Intent intent(Context context) {
        return new Intent(context, PrimeActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        page("Prime Video", 51);
        tag(left, tr("Patched copy   ·   No ADB"));
        filter = button(left, "", 46, v -> toggle());
        copy = button(left, "", 46, v -> open());
        note = line(left, "", 16, 86, MUTED, false);
        tag(left, tr("Purchase protection"));
        button(left, tr("Set up the Amazon PIN"), 46,
                v -> startActivity(new Intent(this, PinActivity.class)));
        tag(right, tr("Official app"));
        line(right, tr("Find titles you can watch"), 23, 48, PAPER, true);
        line(right, tr("Open the Prime tab in Prime Video. For channels you already pay for, select their icon in your subscriptions."),
                17, 100, MUTED, false);
        official = button(right, "", 46, v -> Players.official(this, PRIME.original));
        button(right, tr("Manage copy and updates"), 46, v -> manage());
        button(right, tr("Back"), 42, v -> finish());
        update(foot, tr("The filter can miss an offer or hide an included title. Purchases remain possible.\n") +
                tr("Turn on Amazon purchase restrictions to prevent accidental charges."));
        filter.requestFocus();
    }

    private boolean enabled() {
        return prefs.getBoolean(CopySettings.HIDE_EXTRAS, false);
    }

    private void manage() {
        startActivity(CopiesActivity.intent(this, PRIME));
    }

    private void open() {
        if (state == null) { fetch(); return; }
        if (state.configurable()) Players.copy(this, PRIME);
        else manage();
    }

    private void toggle() {
        if (enabled()) {
            prefs.edit().putBoolean(CopySettings.HIDE_EXTRAS, false).apply();
            refresh();
            toast(tr("The filter will be off when you reopen the copy."));
            return;
        }
        new AlertDialog.Builder(this).setTitle(tr("Hide extra offers in the copy?"))
                .setMessage(tr("The copy looks for the yellow shopping bag and covers matching tiles. ") +
                        tr("When it also recognises the selection frame, it ignores OK on that tile.\n\n") +
                        tr("The filter processes the menu on this TV. It saves and sends no images. ") +
                        tr("Videos and the official app stay unchanged.\n\n") +
                        tr("Some offers remain accessible. Set up an Amazon PIN and purchase restrictions."))
                .setNegativeButton(tr("Cancel"), null)
                .setPositiveButton(tr("Enable"), (dialog, id) -> {
                    prefs.edit().putBoolean(CopySettings.HIDE_EXTRAS, true).apply();
                    refresh();
                    copy.requestFocus();
                }).show();
    }

    private void refresh() {
        PlayerState s = state;
        boolean active = enabled();
        update(filter, tr("Hide extra offers   ·   ") + (active ? tr("Yes") : tr("No")));
        if (s == null) {
            update(status, tr("Checking…"));
            update(copy, tr("Check copy"));
            update(official, tr("Open original"));
            update(note, tr("Checking the version and signature on this TV…"));
            return;
        }
        update(status, s.status());
        update(copy, s.configurable() ? tr("Open copy") : s.oldPatch() ? tr("Refresh patch")
                : s.available() ? tr("Create Prime Video copy") : tr("Check Prime Video version"));
        update(official, s.source != null ? tr("Open original") : tr("Install Prime Video"));
        note.setTextColor(active && !s.configurable() ? WARM : MUTED);
        update(note, !active ? tr("This experimental filter covers offers with a yellow shopping bag. You can set frame rate matching separately.")
                : s.configurable() ? tr("The filter takes effect when you open the copy. Use the arrows to move past a hidden offer.")
                : s.oldPatch() ? tr("Rebuild the copy once to enable the filter. Later changes take effect when you reopen it.")
                : s.available() ? tr("Saved. Create and install a copy to use the filter. The original stays unchanged.")
                : s.reason());
    }

    private void fetch() {
        snapshots(new PlayerApp[]{PRIME}, values -> {
            state = values[0];
            refresh();
        });
    }

    @Override public void onResume() {
        super.onResume();
        refresh();
        fetch();
    }
}
