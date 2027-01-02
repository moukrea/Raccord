package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import dev.cadence.copy.PlayerApp;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;

/** Choose a source with the remote, inspect its signer, then explicitly select individual patches. */
public final class PatchesActivity extends TvPage {
    private static final int PICK = 53;
    private static final ExecutorService TASKS = Executors.newSingleThreadExecutor();
    private PatchStore store;
    private PlayerState state;
    private TextView activity;
    private Future<?> running;
    private boolean ready, waiting, runningTask, resumed, offerModule;
    private int generation;
    private String previousInstall = "";
    private Runnable whenVisible;

    static Intent intent(Context context, PlayerApp player, boolean offerModule) {
        return new Intent(context,PatchesActivity.class).putExtra("player",player.original)
                .putExtra("offerModule",offerModule);
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        PlayerApp app = PlayerApp.original(getIntent().getStringExtra("player"));
        offerModule = saved == null && getIntent().getBooleanExtra("offerModule",false);
        store = new PatchStore(this, app);
        page(tr("Morphe sources"), 46);
        update(status, app.title);
        update(foot, tr("Only continue if you trust these authors. Added code runs in the player with its permissions."));
    }

    private TvDialog dialog(String title) {
        return new TvDialog(this).setTitle(title).setNegativeButton(tr("Cancel"), null);
    }

    private void refresh(String message) {
        String installAtRequest = ModuleInstall.message;
        snapshots(new PlayerApp[]{store.player}, found -> {
            if (runningTask || !resumed) return;
            state = found[0];
            render(installAtRequest.equals(ModuleInstall.message) ? message : ModuleInstall.message);
        });
    }

    private void render(String message) {
        ready = PatchClient.ready(this);
        waiting = ModuleInstall.downloading || ModuleInstall.session(this) >= 0;
        previousInstall = ModuleInstall.message;
        left.removeAllViews();
        right.removeAllViews();
        tag(left, tr("Sources for ") + store.player.title);
        View focus = null;
        if (state.available()) {
            if (!ready || waiting) {
                if (waiting) {
                    if (!ModuleInstall.downloading) focus = button(left, tr("Cancel installation"), 44, v -> {
                        ModuleInstall.cancel(this);
                        refresh(ModuleInstall.message);
                    });
                } else {
                    focus = button(left, PlayerState.find(this, PatchClient.MODULE) == null ?
                            tr("Install patch module") : tr("Update patch module"), 44, v -> install());
                }
            } else {
                focus = button(left, "TV Stream Patches   ·   1.3.2", 44, v -> featured());
                button(left, tr("Add from GitHub"), 44, v -> github());
                button(left, tr("Import a .mpp file"), 44, v -> pick());
            }
        }
        List<PatchStore.Source> sources;
        try {
            sources = store.read();
        } catch (IOException bad) {
            sources = Collections.emptyList();
            message = bad.getMessage();
            button(left, tr("Reset selection"), 43, v -> reset());
        }
        int count = 0;
        for (PatchStore.Source source : sources) count += source.selected.size();
        if (!sources.isEmpty()) {
            button(left, tr("Saved sources") + "   ·   " + sources.size(), 44, v -> saved());
            button(left, tr("Clear selection"), 44, v -> clearChoices());
        }
        View back = button(left, tr("Back"), 44, v -> finish());
        tag(right, ready ? tr("Selected patches") + "   ·   " + count : tr("Optional module"));
        if (!state.available()) {
            line(right, state.reason(), 18, 110, PAPER, true);
            line(right,tr("Raccord checks each optional patch against the installed app version."),16,84,MUTED,false);
            if (state.source == null) {
                focus = link(right,tr("View on Google Play"),44,v -> Players.store(this,store.player.original));
            }
        } else if (!ready) {
            line(right, tr("Add features to the copy"), 21, 43, PAPER, true);
            line(right, tr("Android installs a separate module from the same Raccord release. It runs Morphe locally, without network access or copy signing keys."), 16, 104, MUTED, false);
            line(right, tr("The built-in patches are already available on the app page."), 16, 79, PAPER, false);
        } else if (count == 0) {
            line(right, tr("Choose a patch source"), 21, 43, PAPER, true);
            line(right, store.player == PlayerApp.PRIME ?
                    tr("TV Stream Patches offers an experimental quality setting on supported Prime Video versions.") :
                    tr("On supported Disney+ versions you can skip the launch animation or hide the rating prompt."), 16, 83, PAPER, false);
            line(right, sources.isEmpty() ?
                    tr("Choose a source to see which patches work with this version. Select the patches you want before you rebuild the copy.") :
                    tr("Use Saved sources to review options. Only compatible patches are listed. No patch is selected automatically."),
                    16, 97, MUTED, false);
        } else {
            ScrollView scroll = new ScrollView(this);
            LinearLayout list = new LinearLayout(this);
            list.setOrientation(LinearLayout.VERTICAL);
            scroll.addView(list);
            right.addView(scroll, LinearLayout.LayoutParams.MATCH_PARENT, dp(137));
            for (PatchStore.Source source : sources) if (!source.selected.isEmpty()) {
                TextView label = line(list, source.label, 14, 25, MUTED, true);
                label.setSingleLine(true);
                for (String name : source.selected) {
                    TextView item = line(list, "✓   " + PatchStore.title(source, name), 16, 30, PAPER, true);
                    item.setSingleLine(true);
                }
            }
            line(right, tr("Go back to the app page, then prepare and install the copy. Rebuild again to remove a patch."), 16, 83, MUTED, false);
        }
        activity = line(right, message, 15, 86, ACCENT, true);
        if (!message.isEmpty()) activity.setContentDescription(message);
        update(status, store.player.title + (state.source == null ? "" : "   ·   " + PlayerState.version(state.source)));
        (focus == null ? back : focus).requestFocus();
        if (offerModule) {
            offerModule = false;
            // Direct entry from a copy with saved patches. Confirm every
            // download, and keep the sources page available on Cancel.
            if (state.available() && count > 0 && !ready && !waiting) install();
        }
    }

    private void install() {
        if (PlayerState.find(this, PatchClient.MODULE) != null && !PatchClient.sameSigner(this)) {
            update(activity, tr("The installed module has a different signature."));
            return;
        }
        boolean allow = getPackageManager().canRequestPackageInstalls();
        dialog(tr("Morphe patches")).setMessage(allow ?
                tr("Download raccord-morphe.apk from Raccord’s GitHub release? Check the Android prompt, then choose Install.") :
                tr("Allow Raccord to install apps. Return here and select the module again."))
                .setPositiveButton(allow ? tr("Download") : tr("Allow installation"), (d, i) -> {
                    if (allow) {
                        ModuleInstall.install(this);
                        render(ModuleInstall.message);
                    } else {
                        try {
                            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (RuntimeException e) {
                            toast(tr("In Security settings, allow Raccord to install apps."));
                        }
                    }
                }).show();
    }

    private void featured() {
        try {
            for (PatchStore.Source source : store.read()) {
                if (PatchSource.isFeatured(source.digest)) { edit(source); return; }
            }
        } catch (IOException failed) { toast(failed.getMessage()); return; }
        dialog("TV Stream Patches   ·   1.3.2").setMessage(PatchSource.FEATURED + "\n\n" +
                tr("Download the signed bundle from GitHub? Raccord checks the exact file and signing key before listing options."))
                .setPositiveButton(tr("Download"), (d, i) -> fetch(PatchSource.FEATURED, true)).show();
    }

    private void github() {
        EditText text = new EditText(this);
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        text.setSingleLine(true);
        text.setHint(tr("owner/repository"));
        text.setTextColor(PAPER);
        text.setHintTextColor(MUTED);
        dialog(tr("Add from GitHub")).setMessage(tr("Enter a public project or its GitHub address. The latest stable release must have one signed .mpp."))
                .setView(text).setPositiveButton(tr("Download"), (d, i) -> fetch(text.getText().toString(), false)).show();
    }

    private void pick() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*").putExtra(Intent.EXTRA_LOCAL_ONLY, true), PICK);
        } catch (RuntimeException e) {
            try {
                startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("*/*")
                        .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_LOCAL_ONLY, true), PICK);
            } catch (RuntimeException missing) {
                update(activity, tr("No file picker on this TV. Use Add from GitHub or install a file manager."));
            }
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == PICK && result == RESULT_OK && data != null && data.getData() != null) {
            Uri file = data.getData();
            whenVisible = () -> task(tr("Checking the signature…"), () -> store.local(file), this::review);
        }
    }

    private void fetch(String project, boolean featured) {
        task(tr("Downloading and checking the signature…"), () -> store.github(project, featured), this::review);
    }

    private void review(PatchStore.Source source) {
        boolean replacement = false;
        try {
            for (PatchStore.Source saved : store.read()) {
                if (!source.repo.isEmpty() && source.repo.equalsIgnoreCase(saved.repo)) replacement = true;
            }
        } catch (IOException bad) { toast(bad.getMessage()); return; }
        String info = (source.repo.isEmpty() ? tr("Local file") : source.repo) + "\n" + source.label + "\n" +
                tr("Signing key   ·   ") + source.fingerprint + "\n\n" +
                (PatchSource.isFeatured(source.digest) ? tr("File and signing key match the suggested release.") :
                        tr("Check the fingerprint with the author. A valid signature alone cannot establish trust.")) + "\n" +
                tr("Listing patches runs code in the module. Selected code runs inside your copy and may access its account.") +
                (replacement ? "\n" + tr("Replacing this source clears its selection. Choose the patches again.") : "");
        dialog(tr("Trust this source?")).setMessage(info)
                .setPositiveButton(tr("Trust and list"), (d, i) ->
                        task(tr("Checking compatible patches…"), () -> store.approve(source, state), saved -> {
                            render("");
                            choose(saved.first, saved.second, new ArrayList<>(),0);
                        }))
                .setOnDismissListener(d -> { if (!runningTask) store.discard(); }).show();
    }

    private void saved() {
        try {
            List<PatchStore.Source> sources = store.read();
            String[] labels = new String[sources.size()];
            for (int i = 0; i < labels.length; i++) {
                PatchStore.Source source = sources.get(i);
                labels[i] = source.label + "   ·   " + source.selected.size();
            }
            dialog(tr("Saved sources")).setItems(labels, (d, which) -> manage(sources.get(which))).show();
        } catch (IOException bad) { toast(bad.getMessage()); }
    }

    private void manage(PatchStore.Source source) {
        TvDialog builder = dialog(source.label).setMessage(
                (source.repo.isEmpty() ? tr("Local file") : source.repo) + "\n" + tr("Signing key   ·   ") +
                source.fingerprint + "\n\n" + tr("Selected patches") + "   ·   " + source.selected.size() +
                "\n" + PatchStore.selection(source,"\n") + "\n\n" + tr("Changes take effect when you rebuild the copy."));
        if (ready && state.available()) builder.setPositiveButton(tr("Choose patches"), (d, i) -> edit(source));
        builder.setNeutralButton(tr("Remove source"), (d, i) ->
                task(tr("Saving…"), () -> { store.replace(source, null); return ""; }, s -> refresh(tr("Source removed."))));
        builder.show();
    }

    private void reset() {
        dialog(tr("Reset selection")).setMessage(tr("Remove all sources and patches for this player?"))
                .setPositiveButton(tr("Remove"), (d, i) ->
                        task(tr("Saving…"), () -> { store.reset(); return ""; }, s -> refresh(tr("Selection saved.")))).show();
    }

    private void clearChoices() {
        dialog(tr("Clear selection")).setMessage(tr("Keep the sources and deselect every extra patch for this player?"))
                .setPositiveButton(tr("Clear selection"), (d, i) -> task(tr("Saving…"),
                        () -> { store.clearChoices(); return ""; }, s -> refresh(tr("Selection saved.")))).show();
    }

    private void edit(PatchStore.Source source) {
        task(tr("Checking compatible patches…"), () -> store.options(source, state), entries -> {
            if (entries.length() == 0) {
                refresh(tr("No compatible patches for this version. Remove this source or clear your selection."));
                return;
            }
            choose(source, entries, new ArrayList<>(source.selected),0);
        });
    }

    private void choose(PatchStore.Source source, JSONArray entries, List<String> selected, int focus) {
        boolean[] checked = new boolean[entries.length()];
        List<String> names = new ArrayList<>(), labels = new ArrayList<>();
        for (int i = 0; i < entries.length(); i++) {
            String name = entries.optJSONObject(i).optString("name");
            names.add(name);
            checked[i] = selected.contains(name);
            labels.add(PatchStore.title(source, name));
        }
        selected.retainAll(names);
        dialog(store.player.title + "   ·   " + source.label)
                .checkedItems(checked).focusedItem(focus)
                .setItems(labels.toArray(new String[0]), (d, i) -> {
                    String name = names.get(i);
                    JSONObject item = entries.optJSONObject(i);
                    String summary = PatchSource.clean(item.optString("description"), 360);
                    if (PatchSource.isFeatured(source.digest)) {
                        if (name.equals("Force highest quality")) summary = tr("Experimental. Tells Prime the device supports every quality. Unsupported formats may stutter or fail to play.");
                        if (name.equals("Skip launch video")) summary = tr("Skip the Disney+ intro animation when opening the app.");
                        if (name.equals("Hide rating prompt")) summary = tr("Hide requests to rate Disney+ on Google Play.");
                    }
                    String related = PatchSource.clean(item.optString("dependencies"), 200);
                    if (!related.isEmpty()) summary += "\n\n" + tr("Also required   ·   ") + related;
                    if (item.optInt("options") > 0) summary += "\n\n" + tr("Uses the author’s default options.");
                    boolean enabled = selected.contains(name);
                    TvDialog details = dialog(PatchStore.title(source, name)).setMessage(summary)
                            .setPositiveButton(enabled ? tr("Deselect") : tr("Select patch"), (row, n) -> {
                                if (enabled) selected.remove(name); else selected.add(name);
                            });
                    details.setOnDismissListener(row -> choose(source, entries, selected,i)).show();
                })
                .setPositiveButton(tr("Save selection"), (d, i) -> task(tr("Saving…"), () -> {
                    store.replace(source, source.selection(selected));
                    return "";
                }, result -> refresh(tr("Selection saved. Prepare and install the copy to apply it.")))).show();
    }

    private <T> void task(String label, Callable<T> work, Consumer<T> done) {
        if (runningTask) { toast(tr("Please wait…")); return; }
        runningTask = true;
        int token = ++generation;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        update(activity, label);
        for (int i = 0; i < left.getChildCount(); i++) left.getChildAt(i).setEnabled(false);
        running = TASKS.submit(() -> {
            try {
                T result = work.call();
                finishTask(token, () -> done.accept(result));
            } catch (Exception | OutOfMemoryError | LinkageError e) {
                Log.w("Raccord", "Patch task stopped (" + e.getClass().getSimpleName() + ")");
                String reason = e instanceof IOException && e.getMessage() != null &&
                        e.getMessage().indexOf('/') < 0 && e.getMessage().length() < 150 &&
                        !e.getMessage().contains("http") ? e.getMessage() :
                        tr("Could not read the source. Check the file, connection and module version.");
                store.discard();
                finishTask(token, () -> refresh(reason));
            }
        });
    }

    private void finishTask(int token, Runnable next) {
        ui.post(() -> {
            if (isFinishing() || isDestroyed() || token != generation) return;
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            runningTask = false;
            update(activity, "");
            for (int i = 0; i < left.getChildCount(); i++) left.getChildAt(i).setEnabled(true);
            if (getCurrentFocus() == null) left.requestFocus();
            if (resumed) next.run();
            else whenVisible = next;
        });
    }

    private final Runnable monitor = new Runnable() {
        @Override public void run() {
            if (isFinishing()) return;
            if (!runningTask && state != null && (ready != PatchClient.ready(PatchesActivity.this) ||
                    waiting != (ModuleInstall.downloading || ModuleInstall.session(PatchesActivity.this) >= 0) ||
                    !previousInstall.equals(ModuleInstall.message))) render(ModuleInstall.message);
            Intent pending = ModuleInstall.take();
            if (pending != null) {
                try { startActivity(pending); }
                catch (RuntimeException failed) { ModuleInstall.cancel(PatchesActivity.this); }
            }
            ui.postDelayed(this, waiting ? 400 : 1500);
        }
    };

    @Override public void onResume() {
        super.onResume();
        resumed = true;
        if (!runningTask) {
            Runnable next = whenVisible;
            whenVisible = null;
            if (next != null) {
                if (state == null) {
                    snapshots(new PlayerApp[]{store.player}, found -> { state = found[0]; render(""); next.run(); });
                } else next.run();
            } else refresh(ModuleInstall.message);
        }
        monitor.run();
    }

    @Override public void onPause() {
        resumed = false;
        ui.removeCallbacks(monitor);
        super.onPause();
    }

    @Override public void onDestroy() {
        generation++;
        if (running != null && !running.isDone()) running.cancel(true);
        super.onDestroy();
    }
}
