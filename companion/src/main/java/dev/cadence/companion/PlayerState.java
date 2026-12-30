package dev.cadence.companion;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;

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

    private static PackageInfo find(Context c, String id) {
        try {
            return c.getPackageManager().getPackageInfo(id, PackageManager.GET_META_DATA |
                    (Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES));
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private static String signer(PackageInfo info) {
        if (info == null) return "";
        Signature[] array = Build.VERSION.SDK_INT >= 28
                ? (info.signingInfo == null ? null : info.signingInfo.getApkContentsSigners()) : info.signatures;
        return array != null && array.length == 1 ? PlayerApp.fingerprint(array[0].toByteArray()) : "";
    }

    private static long code(PackageInfo info) {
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

    String status() {
        if (source == null) return "Original absent";
        if (!trusted) return "Signature inconnue";
        if (installed == null) return "Copie à créer";
        if (!own) return "Autre signature";
        if (newer()) return "Mise à jour";
        if (copyVersion > officialVersion) return "Copie plus récente";
        if (oldPatch()) return "Patch à refaire";
        return "À jour";
    }

    String reason() {
        if (source == null) return "Installe d’abord la version officielle pour Android TV depuis le Play Store.";
        if (!trusted) return "La signature de l’éditeur ne correspond pas à celle connue de Raccord.";
        if (installed != null && !own) {
            return "Cette copie dépend d’une autre clé. Mets-la à jour avec son outil d’origine. L’original reste disponible.";
        }
        if (copyVersion > officialVersion) return "Mets d’abord à jour l’original sur le Play Store. Aucun retour en arrière.";
        return "";
    }

    static String version(PackageInfo info) {
        if (info == null) return "absente";
        return info.versionName == null || info.versionName.trim().isEmpty() ?
                "version " + code(info) : info.versionName;
    }

    List<File> inputs() throws IOException {
        if (!available()) throw new IOException(reason());
        ApplicationInfo a = source.applicationInfo;
        if (a == null || a.sourceDir == null) throw new IOException("Original illisible sur cette TV.");
        List<File> files = new ArrayList<>();
        files.add(new File(a.sourceDir));
        if (a.splitSourceDirs != null) {
            for (String part : a.splitSourceDirs) files.add(new File(part));
        }
        return files;
    }

    void checkAgain(Context context, String identity) throws IOException {
        PlayerState now = new PlayerState(context, app);
        if (!now.available() || !Objects.equals(now.key, identity) || now.officialVersion != officialVersion ||
                now.copyVersion != copyVersion || source.lastUpdateTime != now.source.lastUpdateTime ||
                !Arrays.equals(source.splitRevisionCodes, now.source.splitRevisionCodes) ||
                !inputs().equals(now.inputs())) {
            throw new IOException("Une version a changé pendant la préparation. Relance la création.");
        }
    }
}
