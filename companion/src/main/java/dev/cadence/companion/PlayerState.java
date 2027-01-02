package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;

import dev.cadence.copy.CopyBuilder;
import dev.cadence.copy.PlayerApp;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** Snapshots are compared a second time before installation in case Play replaced the source. */
final class PlayerState {
    final PlayerApp app;
    final PackageInfo source, installed;
    final long officialVersion, copyVersion;
    final boolean trusted, own;
    final String key;
    final String patchSet;
    final String moduleAction;

    static PackageInfo find(Context c, String id) {
        try {
            return c.getPackageManager().getPackageInfo(id, PackageManager.GET_META_DATA |
                    (Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES));
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    static String signer(PackageInfo info) {
        if (info == null) return "";
        Signature[] array = Build.VERSION.SDK_INT >= 28
                ? (info.signingInfo == null ? null : info.signingInfo.getApkContentsSigners()) : info.signatures;
        return array != null && array.length == 1 ? PlayerApp.fingerprint(array[0].toByteArray()) : "";
    }

    static long code(PackageInfo info) {
        if (info == null) return -1;
        return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode & 0xffffffffL;
    }

    PlayerState(Context context, PlayerApp app) {
        this.app = app;
        source = find(context, app.original);
        installed = find(context, app.copy);
        officialVersion = code(source);
        copyVersion = code(installed);
        trusted = app.publisher.equals(signer(source));
        key = SigningKeys.current(app);
        own = installed != null && !key.isEmpty() && key.equals(signer(installed));
        patchSet = new PatchStore(context, app).current();
        moduleAction = available() && hasExtras() ? PatchClient.requiredAction(context) : "";
    }

    boolean hasExtras() {
        return !patchSet.isEmpty() && !"invalid".equals(patchSet);
    }

    boolean available() {
        return trusted && (installed == null || own) && officialVersion >= copyVersion;
    }

    boolean newer() {
        return trusted && own && officialVersion > copyVersion;
    }

    boolean configurable() {
        return own && installed.applicationInfo != null && installed.applicationInfo.metaData != null
                && installed.applicationInfo.metaData.getBoolean("dev.cadence.tv.managed", false);
    }

    boolean oldPatch() {
        return available() && own && !configurable();
    }

    boolean currentPatch() {
        return configurable() && installed.applicationInfo.metaData.getInt(CopyBuilder.PATCH_MARKER, 0)
                >= CopyBuilder.requiredRevision(app);
    }

    boolean patchAvailable() {
        // Copies signed on another device cannot be upgraded by this installation.
        return available() && own && officialVersion == copyVersion && (!currentPatch()
                || changedSelection());
    }

    boolean changedSelection() {
        return configurable() && !patchSet.equals(installed.applicationInfo.metaData.getString(CopyBuilder.EXTRAS_MARKER, ""));
    }

    boolean updateAvailable() {
        return newer() || patchAvailable();
    }

    String status() {
        if (source == null) return tr("Original missing");
        if (!trusted) return tr("Unknown signature");
        if (installed == null) return tr("No copy yet");
        if (!own) return tr("Different signer");
        if (newer()) return tr("Update available");
        if (copyVersion > officialVersion) return tr("Newer copy");
        if (oldPatch()) return tr("Rebuild needed");
        if (patchAvailable()) return tr("Rebuild available");
        return tr("Up to date");
    }

    String reason() {
        if (source == null) return tr("Install the official Android TV app from Google Play first.");
        if (!trusted) return tr("The publisher signature differs from the one Raccord recognises.");
        if (installed != null && !own) {
            return tr("A different tool signed this copy. Use that tool to update it. The original is still available.");
        }
        if (copyVersion > officialVersion) return tr("Update the original on Google Play first. Raccord keeps the newer copy.");
        return "";
    }

    static String version(PackageInfo info) {
        if (info == null) return tr("missing");
        return info.versionName == null || info.versionName.trim().isEmpty() ?
                "version " + code(info) : info.versionName;
    }

    List<File> inputs() throws IOException {
        if (!available()) throw new IOException(reason());
        ApplicationInfo a = source.applicationInfo;
        if (a == null || a.sourceDir == null) throw new IOException(tr("Cannot read the original on this TV."));
        List<File> files = new ArrayList<>();
        files.add(new File(a.sourceDir));
        if (a.splitSourceDirs != null) {
            for (String part : a.splitSourceDirs) files.add(new File(part));
        }
        return files;
    }

    void checkAgain(Context context, String identity) throws IOException {
        PlayerState now = new PlayerState(context, app);
        if (!now.available() || !Objects.equals(now.key, identity) || !now.patchSet.equals(patchSet) ||
                now.officialVersion != officialVersion ||
                now.copyVersion != copyVersion || source.lastUpdateTime != now.source.lastUpdateTime ||
                !Arrays.equals(source.splitRevisionCodes, now.source.splitRevisionCodes) ||
                !inputs().equals(now.inputs())) {
            throw new IOException(tr("A version changed during preparation. Please try again."));
        }
    }
}
