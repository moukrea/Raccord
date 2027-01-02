package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import dev.cadence.copy.CopyBuilder;
import dev.cadence.copy.PlayerApp;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Local, explicitly approved sources. A change to a file never silently enables a new patch. */
final class PatchStore {
    static final int MAX_SOURCES = 4;
    private static final String PREFIX = "morphe.";
    private final Context context;
    private final SharedPreferences prefs;
    private final File folder;
    final PlayerApp player;

    static final class Source {
        final File file;
        final String digest, signer, label, repo, fingerprint;
        final List<String> selected;

        Source(File file, String hash, String key, String title, String project, String fingerprint, List<String> names) {
            this.file = file;
            digest = hash;
            signer = key;
            label = title;
            repo = project;
            this.fingerprint = fingerprint;
            selected = Collections.unmodifiableList(new ArrayList<>(new TreeSet<>(names)));
        }

        Source selection(List<String> names) {
            return new Source(file, digest, signer, label, repo, fingerprint, names);
        }

        JSONObject asJson() throws Exception {
            return new JSONObject().put("digest", digest).put("signer", signer).put("label", label)
                    .put("repo", repo).put("fingerprint", fingerprint).put("patches", new JSONArray(selected));
        }
    }

    PatchStore(Context c, PlayerApp player) {
        this.context = c.getApplicationContext();
        this.prefs = context.getSharedPreferences("patches", Context.MODE_PRIVATE);
        this.player = player;
        folder = new File(context.getFilesDir(), "patches-" + player.name());
    }

    List<Source> read() throws IOException {
        List<Source> sources = new ArrayList<>();
        try {
            JSONArray data = new JSONArray(prefs.getString(PREFIX + player.name(), "[]"));
            if (data.length() > MAX_SOURCES) throw new IOException();
            for (int i = 0; i < data.length(); i++) {
                JSONObject item = data.getJSONObject(i);
                String hash = item.getString("digest");
                if (!hash.matches("[0-9a-f]{64}")) throw new IOException();
                List<String> selected = new ArrayList<>();
                JSONArray names = item.getJSONArray("patches");
                for (int j = 0; j < names.length(); j++) {
                    PatchSource.validateName(names.getString(j));
                    selected.add(names.getString(j));
                }
                sources.add(new Source(new File(folder, hash + ".mpp"), hash, item.getString("signer"),
                        item.getString("label"), item.getString("repo"), item.getString("fingerprint"), selected));
            }
            return sources;
        } catch (Exception problem) {
            throw new IOException(tr("Could not read the patch selection. Reset it and try again."));
        }
    }

    static String title(Source source, String name) {
        if (!PatchSource.isFeatured(source.digest)) return name;
        switch (name) {
            case "Force highest quality": return tr("Force highest quality");
            case "Skip launch video": return tr("Skip launch video");
            case "Hide rating prompt": return tr("Hide rating prompt");
            default: return name;
        }
    }

    static String selection(Source source, String separator) {
        List<String> names = new ArrayList<>();
        for (String name : source.selected) names.add(title(source,name));
        return String.join(separator,names);
    }

    static String identity(List<Source> sources) {
        List<String> keys = new ArrayList<>();
        for (Source source : sources) for (String name : source.selected) keys.add(source.digest + " " + name);
        return PatchSource.selection(keys);
    }

    String current() {
        try { return identity(read()); }
        catch (IOException ignored) { return "invalid"; }
    }

    private void save(List<Source> sources) throws Exception {
        JSONArray array = new JSONArray();
        Set<String> names = new HashSet<>();
        if (sources.size() > MAX_SOURCES) throw new IOException(tr("Remove a source before adding another one."));
        for (Source source : sources) {
            for (String name : source.selected) {
                PatchSource.validateName(name);
                if (!names.add(name)) throw new IOException(tr("This patch name is already selected in another source."));
            }
            array.put(source.asJson());
        }
        if (names.size() > 32) throw new IOException(tr("Select at most 32 patches."));
        if (!prefs.edit().putString(PREFIX + player.name(), array.toString()).commit()) throw new IOException();
        File[] files = folder.listFiles();
        if (files != null) for (File file : files) {
            if (sources.stream().noneMatch(source -> file.equals(source.file))) file.delete();
        }
        Updates.checkLater(context);
    }

    void reset() throws Exception { save(Collections.emptyList()); }

    void clearChoices() throws Exception {
        List<Source> all = new ArrayList<>();
        for (Source source : read()) all.add(source.selection(Collections.emptyList()));
        save(all);
    }

    void replace(Source old, Source selected) throws Exception {
        List<Source> sources = read();
        int i = -1;
        for (int n = 0; n < sources.size(); n++) if (sources.get(n).digest.equals(old.digest)) i = n;
        if (i < 0) throw new IOException(tr("Source changed. Try again."));
        if (selected == null) sources.remove(i);
        else sources.set(i, selected);
        save(sources);
    }

    static String hash(File file) throws Exception {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        try (DigestInputStream stream = new DigestInputStream(new FileInputStream(file), sha)) {
            byte[] buf = new byte[65536];
            while (stream.read(buf) != -1) {
                if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException();
            }
        }
        StringBuilder text = new StringBuilder(64);
        for (byte b : sha.digest()) text.append(Integer.toHexString((b & 255) + 256).substring(1));
        return text.toString();
    }

    Source inspect(File file, String project) throws Exception {
        String digest = hash(file);
        Source source = new Source(file, digest, "", "", project, "", Collections.emptyList());
        JSONObject info = PatchClient.run(context, PatchClient.CHECK, null, Collections.singletonList(source), null, null);
        String label = PatchSource.clean(info.getString("name") + " " + info.getString("version"), 100);
        String signer = info.getString("signer");
        if (signer.equals("lDqKXitwHzi+hC/4zSnP9cvIZhzUP0S1lKfqGLK7m7M=")) {
            throw new IOException(tr("Raccord’s own patches are already included."));
        }
        if (PatchSource.FEATURED.equalsIgnoreCase(project) || PatchSource.isFeatured(digest)) {
            if (!signer.equals(PatchSource.FEATURED_SIGNER)) throw new IOException(tr("The source signing key changed."));
        }
        for (Source existing : read()) {
            if (existing.digest.equals(digest)) throw new IOException(tr("This source is already saved."));
            if (!project.isEmpty() && project.equalsIgnoreCase(existing.repo) && !signer.equals(existing.signer)) {
                throw new IOException(tr("The source signing key changed."));
            }
        }
        return new Source(file, digest, signer, label, project,
                PatchSource.clean(info.getString("fingerprint"), 24), Collections.emptyList());
    }

    private File incoming() {
        return new File(context.getCacheDir(), "import-" + player.name() + ".mpp");
    }

    void discard() { incoming().delete(); }

    Source local(Uri uri) throws Exception {
        if (uri == null || !"content".equals(uri.getScheme())) throw new IOException(tr("Choose a local .mpp file."));
        // Read a single user-selected document. Never request storage access or persist its URI.
        try (InputStream input = context.getContentResolver().openInputStream(uri);
             FileOutputStream out = new FileOutputStream(incoming())) {
            if (input == null || ReleaseInfo.copy(input, out, PatchSource.MAX_BYTES) == 0) throw new IOException();
        }
        return inspect(incoming(), "");
    }

    Source github(String raw, boolean featured) throws Exception {
        String project;
        try { project = PatchSource.repo(raw); }
        catch (IllegalArgumentException bad) { throw new IOException(tr("Enter a GitHub project as owner/repository.")); }
        String url, expected;
        if (featured) {
            if (!project.equals(PatchSource.FEATURED)) throw new IOException();
            url = PatchSource.download(project, PatchSource.FEATURED_TAG, PatchSource.FEATURED_FILE);
            expected = PatchSource.FEATURED_DIGEST;
        } else {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            ReleaseTransport.patches(context, PatchSource.api(project), ReleaseInfo.MAX_METADATA, buf);
            JSONObject json = new JSONObject(new String(buf.toByteArray(), StandardCharsets.UTF_8));
            if (json.getBoolean("draft") || json.getBoolean("prerelease")) throw new IOException();
            JSONArray assets = json.getJSONArray("assets");
            JSONObject asset = null;
            for (int i = 0; i < assets.length(); i++) {
                JSONObject entry = assets.getJSONObject(i);
                if (!entry.getString("name").endsWith(".mpp")) continue;
                if (asset != null) throw new IOException(tr("Several bundles found. Import the .mpp file you want."));
                asset = entry;
            }
            if (asset == null || !"uploaded".equals(asset.getString("state"))) {
                throw new IOException(tr("No .mpp in the latest stable release. Import a file instead."));
            }
            url = PatchSource.download(project, json.getString("tag_name"), asset.getString("name"));
            String hash = asset.getString("digest");
            if (!url.equals(asset.getString("browser_download_url")) || asset.getLong("size") > PatchSource.MAX_BYTES ||
                    !hash.matches("sha256:[0-9a-f]{64}")) throw new IOException();
            expected = hash.substring(7);
        }
        try (FileOutputStream out = new FileOutputStream(incoming())) {
            ReleaseTransport.patches(context, url, PatchSource.MAX_BYTES, out);
        }
        if (!expected.equals(hash(incoming()))) throw new IOException(tr("The download did not match its checksum."));
        return inspect(incoming(), project);
    }

    android.util.Pair<Source, JSONArray> approve(Source candidate, PlayerState playerState) throws Exception {
        List<Source> sources = read();
        if (!candidate.file.equals(incoming()) || !candidate.digest.equals(hash(candidate.file))) throw new IOException();
        List<Source> old = new ArrayList<>();
        for (Source existing : sources) {
            if (!candidate.repo.isEmpty() && candidate.repo.equalsIgnoreCase(existing.repo)) {
                if (!existing.signer.equals(candidate.signer)) throw new IOException(tr("The source signing key changed."));
                old.add(existing);
            }
        }
        sources.removeAll(old);
        if (sources.size() >= MAX_SOURCES) throw new IOException(tr("Remove a source before adding another one."));
        JSONArray options = options(candidate, playerState);
        if (options.length() == 0) {
            throw new IOException(tr("No compatible patches for this TV player version. Nothing was added."));
        }
        File dest = new File(folder, candidate.digest + ".mpp");
        if ((!folder.isDirectory() && !folder.mkdirs()) || !candidate.file.renameTo(dest)) throw new IOException();
        Source saved = new Source(dest, candidate.digest, candidate.signer, candidate.label, candidate.repo,
                candidate.fingerprint, Collections.emptyList());
        sources.add(saved);
        save(sources);
        return android.util.Pair.create(saved, options);
    }

    JSONArray options(Source source, PlayerState state) throws Exception {
        if (!state.available() || state.app != player || !source.digest.equals(hash(source.file))) throw new IOException();
        JSONArray raw = PatchClient.run(context, PatchClient.LIST, state, Collections.singletonList(source),
                null, null).getJSONArray("available");
        JSONArray filtered = new JSONArray();
        for (int i = 0; i < raw.length(); i++) {
            JSONObject item = raw.getJSONObject(i);
            String name = item.getString("name");
            PatchSource.validateName(name);
            if (PatchSource.suggested(source.digest, player, name)) filtered.put(item);
        }
        return filtered;
    }

    CopyBuilder.ExtraPatches selected(PlayerState state) throws IOException {
        List<Source> sources = read();
        sources.removeIf(s -> s.selected.isEmpty());
        if (sources.isEmpty()) return null;
        final String identity = identity(sources);
        return new CopyBuilder.ExtraPatches() {
            @Override public String identity() { return identity; }
            @Override public void apply(File verified, File output) throws Exception {
                for (Source source : sources) {
                    if (!source.digest.equals(hash(source.file))) throw new IOException(tr("The patch file changed. Import it again."));
                    for (String name : source.selected) {
                        if (!PatchSource.suggested(source.digest, player, name)) throw new IOException(tr("Invalid patch selection."));
                    }
                }
                PatchClient.run(context, PatchClient.APPLY, state, sources, verified, output);
            }
        };
    }
}
