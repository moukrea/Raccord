package dev.cadence.companion;

import dev.cadence.core.Rates;

public final class TimingTests {
    private static int checked;
    private static void check(boolean ok, String why) {
        checked++;
        if (!ok) throw new AssertionError(why);
    }

    private static double trace(double fps, double hz, boolean pts, int seconds, long deliveryDelay) {
        long start = 850000000000L;
        long period = Math.round(1e9 / hz);
        LayerTiming timing = new LayerTiming();
        timing.accept(String.valueOf(period), start);
        long now = start;
        for (int i = 0; i < fps * seconds; i++) {
            long wanted = start + Math.round(1e9 * i / fps);
            now = start + Math.round(Math.ceil(1e9 * i / fps / period) * period) + deliveryDelay;
            String row = (pts ? wanted : 0L) + "\t" + now + "\t" + (now - 10000000L);
            timing.accept(row, now);
            timing.accept(row, now); // overlapping ring buffers
        }
        check(timing.active(now), "fresh");
        if (pts) check(timing.stableMs(now) >= 3000, "confirmed history " + fps);
        check(timing.stableMs(now + 2100000000L) == 0, "expired history");
        check(!timing.active(now + 2100000000L), "stale");
        check(timing.rate(now + 2100000000L) == 0, "expired");
        check(timing.count() == Math.ceil(fps * seconds) * (pts ? 2 : 1), "dedup");
        return timing.rate(now);
    }

    private static double scheduled(double fps, int seconds, int loseOneIn, double refresh) {
        long start = 850000000000L;
        long period = Math.round(1e9 / refresh);
        LayerTiming timing = new LayerTiming();
        timing.accept(String.valueOf(period), start);
        long now = start;
        for (int i = 0; i < fps * seconds; i++) {
            if (loseOneIn > 0 && i % loseOneIn == 0) continue;
            now = start + Math.round(1e9 * i / fps / period) * period;
            timing.accept(now + " 0 0", now);
        }
        check(!timing.precise(now), "lattice is quantized " + fps);
        return timing.rate(now);
    }

    public static void main(String[] args) {
        for (double rate : new double[]{Rates.FILM, 24, 25, Rates.NTSC, 30, 50, 2 * Rates.NTSC, 60}) {
            check(trace(rate, 90.5, true, 6, 0) == rate, "desired " + rate);
            check(trace(rate, 90.5, true, 6, 8000000000L) == rate, "late delivery " + rate);
        }
        for (double rate : new double[]{Rates.FILM, 24, 25, Rates.NTSC, 30, 50}) {
            for (double hz : new double[]{2 * Rates.NTSC, 60}) {
                double measured = trace(rate, hz, false, 42, 0);
                check(measured == rate, "vsync " + rate + " at " + hz + " measured " + measured);
            }
        }
        check(trace(24,60,false,3,0) == 0, "short 3:2 signal ambiguous");
        check(trace(60,60,false,32,0) == 0, "display saturation");
        check(scheduled(25, 5, 11, 60) == 25, "25 Hz with dropped pictures");
        check(scheduled(24, 6, 12, 60) == 0, "short 24 Hz, dropped frames");
        check(scheduled(24, 42, 12, 60) == 24, "long 24 Hz, dropped frames");
        check(scheduled(Rates.FILM, 42, 14, 60) == Rates.FILM, "fractional film and drops");
        check(scheduled(Rates.NTSC, 8, 0, 60) == 0, "short rounded NTSC is not 30 Hz");
        check(scheduled(Rates.NTSC, 42, 0, 60) == Rates.NTSC, "long rounded NTSC");
        check(scheduled(60, 42, 0, 60) == 0, "scheduled saturation");
        check(scheduled(24, 42, 3, 60) == 0, "severe drops");
        LayerTiming t = new LayerTiming();
        for (String line : new String[]{"", "123", "0 0 0", "0 9223372036854775807 1",
                "Permission Denial", "0 0 98500000000", "1 2 3"}) t.accept(line,100000000000L);
        check(!t.active(100000000000L), "bad input");
        long shown = 100000000000L;
        t.accept("16666667", shown);
        for (int i = 0; i < 110; i++) {
            long wanted = 96000000000L + Math.round(1e9 * i / Rates.FILM);
            t.accept(wanted + " 9223372036854775807 1", shown);
            t.accept(wanted + " " + shown + " 1", shown);
            shown += 41708333L;
        }
        check(t.precise(shown) && t.stableMs(shown) >= 3000, "pending slots later presented");
        check(Targets.layer("SurfaceView - com.netflix.ninja/lab.cadence.Player#0") == 1, "API 30");
        check(Targets.layer("SurfaceView[com.amazon.amazonvideo.livingroom/.Player](BLAST)#84") == 0, "BLAST");
        check(Targets.layer("SurfaceView[com.disney.disneyplus/.Video]#86") == 2, "Disney");
        check(Targets.layer("SurfaceView[com.disney.disneyplus.debug/.Video]#45") == -1, "similar ID");
        check(Targets.layer("SurfaceView[org.com.netflix.ninja/.Test]#42") == -1, "prefixed ID");
        check(Targets.layer("SurfaceView[dev.cadence.alt.netflix/com.netflix.ninja]#42") == -1, "patched window");
        check(Targets.layer("SurfaceView[dev.cadence.alt.prime/com.amazon.amazonvideo.livingroom/.Test]#42") == -1,
                "clone with original Java name");
        check(Targets.layer("Background for -SurfaceView - com.netflix.ninja/lab.cadence.Player#0") == -1, "background");
        check(Targets.layer("com.disney.disneyplus/.MainActivity") == -1, "UI");
        String menu = "SurfaceView - com.amazon.amazonvideo.livingroom/com.amazon.ignition.IgnitionActivity#0";
        check(Targets.menuOnly(java.util.Set.of(menu), false), "silent Ignite catalogue");
        check(Targets.menuOnly(java.util.Set.of(menu.replace("ignition.IgnitionActivity",
                "ignitionshared.MainActivity")), false), "Ignite activity alias");
        check(!Targets.menuOnly(java.util.Set.of(menu), true), "single Prime surface with audio");
        check(!Targets.menuOnly(java.util.Set.of(menu, menu + "1"), false), "separate player");
        check(!Targets.menuOnly(java.util.Set.of("SurfaceView[com.amazon.amazonvideo.livingroom/.Player]#43"),
                false), "Prime playback unaffected");
        check(!Targets.menuOnly(java.util.Set.of("SurfaceView - com.netflix.ninja/.Test#0"), false),
                "other silent players measured");
        Targets.Scene scene = new Targets.Scene();
        scene.accept("SurfaceView - com.netflix.ninja/.Test#0");
        check(scene.target() == 1, "unique target without activity");
        scene.accept("SurfaceView - com.disney.disneyplus/.Test#0");
        check(scene.target() < 0, "two competing surfaces");
        scene.accept("ActivityRecord{abc u0 com.disney.disneyplus/.Test#0");
        check(scene.target() == 2, "front activity");
        scene.accept("ActivityRecord{xyz u0 com.vendor.launcher/.Main#0");
        check(scene.target() < 0, "background playback");
        System.out.println("OK — " + checked + " assertions, layer identity, timing confidence, expiry");
    }
}
