package dev.cadence.companion;

import dev.cadence.copy.PlayerApp;
import java.io.IOException;
import java.net.URI;
import java.util.List;

public final class PatchSourceTests {
    private static void check(boolean pass) {
        if (!pass) throw new AssertionError("Unexpected patch source result");
    }

    private static void reject(Runnable test) {
        try {
            test.run();
            throw new AssertionError("Unexpected acceptance");
        } catch (IllegalArgumentException expected) { /* closed */ }
    }

    public static void main(String[] args) throws Exception {
        String project = "lab/tv-patches";
        String canonical = "https://github.com/" + project;
        check(PatchSource.repo("  " + canonical + "/ ").equals(project));
        for (String invalid : List.of("lab", "lab/", "lab/../wrong", canonical + "/releases",
                "https://example.org/lab/tv", "http://github.com/lab/tv", "lab/tv?raw", "a/b#fragment"))
            reject(() -> PatchSource.repo(invalid));
        reject(() -> PatchSource.download(project, "v1.0", "test.apk"));
        reject(() -> PatchSource.download(project, "../v1", "test.mpp"));
        String api = PatchSource.api(project);
        String release = PatchSource.download(project, "v1.0", "patches-1.0.mpp");
        String module = ReleaseInfo.DOWNLOAD + "0.7.0/raccord-morphe.apk";
        URI cdn = URI.create("https://release-assets.githubusercontent.com/releases/download?key=123");
        for (String url : List.of(api, module, release)) {
            check(PatchSource.accepts(url, URI.create(url)));
            check(!PatchSource.accepts(url, URI.create(url + "#extra")));
            check(!PatchSource.accepts(url, URI.create(url.replace("https:", "http:"))));
            check(!PatchSource.accepts(url, URI.create("https://release-assets.githubusercontent.com.example.org/test")));
            check(!PatchSource.accepts(url, URI.create("https://release-assets.githubusercontent.com:443/test")));
            check(!PatchSource.accepts(url, URI.create("https://test@release-assets.githubusercontent.com/test")));
        }
        check(!PatchSource.accepts(api, cdn));
        check(PatchSource.accepts(module, cdn));
        check(PatchSource.accepts(release, cdn));
        check(!PatchSource.accepts(release.replace("/download/", "/other/"), cdn));
        check(!PatchSource.accepts(release.replace("/releases/", "/other/"), cdn));
        check(!PatchSource.accepts(module.replace("0.7.0", "latest"), cdn));
        String digest = PatchSource.FEATURED_DIGEST;
        check(PatchSource.suggested(digest, PlayerApp.DISNEY, "Skip launch video"));
        check(!PatchSource.suggested(digest, PlayerApp.PRIME, "Skip launch video"));
        check(PatchSource.suggested(digest, PlayerApp.PRIME, "Force highest quality"));
        check(!PatchSource.suggested(digest, PlayerApp.DISNEY, "Force highest quality"));
        check(!PatchSource.suggested(digest, PlayerApp.PRIME, "Unlisted"));
        check(PatchSource.selection(List.of()).isEmpty());
        String key = PatchSource.selection(List.of("a", "b"));
        check(key.equals(PatchSource.selection(List.of("b", "a"))));
        check(!key.equals(PatchSource.selection(List.of("ab"))));
        for (String invalid : List.of("", "extra\nname", "extra\u202ename", " leading", "a".repeat(121))) {
            try {
                PatchSource.validateName(invalid);
                throw new AssertionError("Invalid name allowed");
            } catch (IOException expected) { /* closed */ }
        }
        System.out.println("PASS · patch projects, download hosts, curated choices and selection identity");
    }
}
