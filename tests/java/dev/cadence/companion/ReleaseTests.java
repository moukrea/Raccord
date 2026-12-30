package dev.cadence.companion;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;

/** Assertions on the actual release and redirect policy. No network connection. */
public final class ReleaseTests {
    private static void require(boolean value) {
        if (!value) throw new AssertionError();
    }

    private static void reject(String version, String link, String hash, int bytes) throws Exception {
        try {
            new ReleaseInfo(version, link, hash, bytes, "");
            throw new AssertionError("Unexpected update accepted");
        } catch (IOException expected) {
            // Expected.
        }
    }

    public static void main(String[] args) throws Exception {
        String tag = "v0.10.11";
        String link = ReleaseInfo.DOWNLOAD + "0.10.11/raccord.apk";
        String hash = "sha256:" + "5a".repeat(32);
        ReleaseInfo release = new ReleaseInfo(tag, link, hash, 3000000, "## New\n- Local checks\n\nInstall\n");
        require(release.notes.equals("New\n• Local checks"));
        require(ReleaseInfo.newer(release.version, "0.9.99"));
        require(!ReleaseInfo.newer("0.10.9", "0.10.11"));
        require(!ReleaseInfo.newer("1.0.0", "1.0.0"));
        require(ReleaseInfo.newer("1.0.0", "0.999.999"));
        for (String invalid : new String[]{null, "0.1.1-beta", "03.0.0", "1.1", "1.0.0\n", "a.3.2", "1000000000.1.1"}) {
            require(!ReleaseInfo.newer(invalid, "0.0.1"));
            require(!ReleaseInfo.newer("1.0.0", invalid));
        }
        reject("v0.9.1", link, hash, 3);
        reject(tag, link + "?other", hash, 4);
        reject(tag, link, hash + "0", 5);
        reject(tag, link, hash, 0);
        reject(tag, link, hash, ReleaseInfo.MAX_APK + 1);
        require(ReleaseInfo.allowed(URI.create(link)));
        require(ReleaseInfo.allowed(URI.create(ReleaseInfo.API)));
        require(ReleaseInfo.allowed(URI.create("https://release-assets.githubusercontent.com/abc?token=test")));
        for (String other : new String[]{"http://release-assets.githubusercontent.com/x",
                "https://github.com/account/repo/releases/latest", "https://example.invalid/raccord.apk",
                "https://release-assets.githubusercontent.com.invalid/test", link + "#different",
                "https://test@release-assets.githubusercontent.com/test", "https://api.github.com:99/",
                ReleaseInfo.DOWNLOAD + "0.1.2/other.apk"}) require(!ReleaseInfo.allowed(URI.create(other)));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        require(ReleaseInfo.copy(new ByteArrayInputStream(new byte[73]), out, 73) == 73);
        try {
            ReleaseInfo.copy(new ByteArrayInputStream(new byte[74]), out, 73);
            throw new AssertionError("Limit not applied");
        } catch (IOException expected) {
            require(out.size() == 73);
        }
        System.out.println("PASS · stable updates, version order, release asset, size limits and redirects");
    }
}
