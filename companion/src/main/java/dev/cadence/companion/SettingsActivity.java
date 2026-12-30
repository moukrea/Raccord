package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;

/** Settings and the update review. Only show Android's confirmation over a visible settings page. */
public final class SettingsActivity extends TvPage {
    private TextView language, theme, automatic, state, check, install, about;
    private static final String[] LANGUAGES = {"system", "en", "fr"};
    private static final String[] THEMES = {"system", "light", "dark"};

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        page(tr("Settings"), 49);
        tag(left, tr("Appearance"));
        String[] langs = {tr("System"), "English", "Français"};
        String[] themes = {tr("System"), tr("Light"), tr("Dark")};
        language = button(left, tr("Language") + "    ·    " + langs[index("language", LANGUAGES)], 45,
                v -> choose("language", tr("Language"), LANGUAGES, langs));
        theme = button(left, tr("Theme") + "    ·    " + themes[index("theme", THEMES)], 45,
                v -> choose("theme", tr("Theme"), THEMES, themes));
        tag(left, "");
        tag(left, tr("Updates"));
        automatic = button(left, "", 45, v -> {
            AppUpdate.enable(this, !AppUpdate.enabled(this));
            refresh();
        });
        button(left, tr("Back to home"), 45, v -> finish());
        tag(right, tr("About"));
        line(right, "Raccord  " + AppUpdate.installedVersion(this), 26, 50, PAPER, true);
        state = line(right, "", 16, 62, MUTED, false);
        install = button(right, "", 45, v -> review());
        check = button(right, tr("Check now"), 45, v -> {
            AppUpdate.check(this, true);
            refresh();
        });
        about = line(right, "", 14, 88, MUTED, false);
        update(foot, tr("Only the updater contacts GitHub. Video timing, the apps you use and your settings stay on this TV.\nAndroid asks before installing an update. Your settings and local signing keys stay in place."));
        refresh();
        String focus = getIntent().getStringExtra("focus");
        getIntent().removeExtra("focus");
        if ("language".equals(focus)) language.requestFocus();
        else if ("theme".equals(focus)) theme.requestFocus();
        else if (AppUpdate.available(this)) install.requestFocus();
        else check.requestFocus();
    }

    private int index(String key, String[] choices) {
        String active = prefs.getString(key, "system");
        for (int i = 1; i < choices.length; i++) if (choices[i].equals(active)) return i;
        return 0;
    }

    private void choose(String key, String title, String[] values, String[] labels) {
        new AlertDialog.Builder(this, dark ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert)
                .setTitle(title).setSingleChoiceItems(labels, index(key, values), (dialog, choice) -> {
                    dialog.dismiss();
                    if (choice == index(key, values)) return;
                    prefs.edit().putString(key, values[choice]).apply();
                    RaccordApp.applyLanguage(this);
                    getIntent().putExtra("focus", key);
                    recreate();
                }).setNegativeButton(tr("Back"), null).show();
    }

    private void review() {
        if (AppUpdate.state == AppUpdate.State.CONFIRM) {
            AppUpdate.cancel(this);
            return;
        }
        if (!AppUpdate.available(this) || AppUpdate.busy()) return;
        if (CopyWork.busy() || CopyWork.stage == CopyWork.Stage.READY) {
            toast(tr("Finish or discard the prepared copy before updating Raccord."));
            return;
        }
        String notes = AppUpdate.notes(this);
        String version = AppUpdate.version(this);
        boolean allowed = getPackageManager().canRequestPackageInstalls();
        String info = allowed ? tr("Download the signed APK from GitHub and open Android’s confirmation?")
                : tr("Allow Raccord to install apps, then return here and select Update.");
        new AlertDialog.Builder(this, dark ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert)
                .setTitle("Raccord " + version)
                .setMessage(notes.isEmpty() ? info : notes + "\n\n" + info)
                .setNegativeButton(tr("Cancel"), null)
                .setPositiveButton(allowed ? tr("Update") : tr("Allow installation"), (dialog, which) -> {
                    if (!version.equals(AppUpdate.version(this))) { refresh(); return; }
                    if (allowed) AppUpdate.install(this);
                    else {
                        try {
                            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (RuntimeException e) {
                            toast(tr("In Security settings, allow Raccord to install apps."));
                        }
                    }
                }).show();
    }

    private void refresh() {
        boolean enabled = AppUpdate.enabled(this);
        boolean newer = AppUpdate.available(this);
        update(automatic, tr("Automatic checks") + "    ·    " + (enabled ? tr("On") : tr("Off")));
        update(about, enabled ? tr("Raccord checks at launch and every six hours. You choose when to update.")
                : tr("Automatic checks are off. Select Check now to look for a release on GitHub."));
        update(status, newer ? tr("Update available") : tr("About"));
        String message;
        switch (AppUpdate.state) {
            case CHECKING: message = tr("Checking GitHub…"); break;
            case CURRENT: message = tr("You have the latest version."); break;
            case AVAILABLE: message = tr("A new version is available. Review the changes before installing."); break;
            case OFFLINE: message = tr("Could not check GitHub. Try again later."); break;
            case DOWNLOADING: message = tr("Downloading and verifying the APK…"); break;
            case CONFIRM: message = tr("Confirm the update in Android."); break;
            case ERROR: message = tr("The update failed. You can still use this version."); break;
            case CANCELLED: message = tr("Update cancelled. Your version is unchanged."); break;
            default: message = tr("Select Check now to look for an update.");
        }
        update(state, message);
        boolean waiting = AppUpdate.state == AppUpdate.State.CONFIRM;
        install.setVisibility(newer ? View.VISIBLE : View.GONE);
        update(install, waiting ? tr("Cancel installation") : tr("Update") + "  " + AppUpdate.version(this));
        update(check, AppUpdate.state == AppUpdate.State.CHECKING ? tr("Checking…") : tr("Check now"));
        check.setAlpha(AppUpdate.busy() ? .6f : 1f);
    }

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            refresh();
            Intent pending = AppUpdate.takeConfirmation(SettingsActivity.this);
            if (pending != null) {
                try { startActivity(pending); }
                catch (RuntimeException error) {
                    AppUpdate.cancel(SettingsActivity.this);
                    toast(tr("Could not open the confirmation on this TV."));
                }
            }
            ui.postDelayed(this, AppUpdate.busy() ? 350 : 1000);
        }
    };

    @Override public void onResume() {
        super.onResume();
        ticker.run();
    }

    @Override public void onPause() {
        ui.removeCallbacks(ticker);
        super.onPause();
    }
}
