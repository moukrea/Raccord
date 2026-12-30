package dev.cadence.core;

import java.util.Random;
import dev.cadence.core.Rates.Mode;

public final class CoreTests {
    private static int checked;
    private static void check(boolean ok, String why) {
        ++checked;
        if (!ok) throw new AssertionError(why);
    }

    private static Mode mode(int id, double hz) { return new Mode(id, 3840, 2160, hz); }

    private static void modes() {
        Mode film = mode(1, 23.976025);
        Mode cinema = mode(2, 24.0);
        Mode tv = mode(3, 50.0);
        Mode ntsc = mode(4, 59.94006);
        Mode desktop = mode(5, 60);
        Mode[] all = {new Mode(10, 1920, 1080, 24), mode(7, 25), desktop, film, cinema, tv, ntsc};
        check(Rates.select(desktop, all, 23.976f) == film, "fractional film");
        check(Rates.select(ntsc, all, 24) == cinema, "integer cinema");
        check(Rates.select(desktop, all, 25) == tv, "25 to 50");
        check(Rates.select(desktop, all, 29.97) == ntsc, "29.97 to 59.94");
        check(Rates.select(ntsc, all, 30) == desktop, "30 to 60");
        check(Rates.select(desktop, all, 59.94) == ntsc, "59.94 vs 60");
        check(Rates.select(desktop, all, 60.000004) == desktop, "60 float error");
        check(Rates.select(ntsc, all, 23.976) != ntsc, "no 3:2");
        check(Rates.select(cinema, new Mode[]{cinema}, 23.976) == null, "24 not 23.976");
        check(Rates.select(desktop, new Mode[]{all[0]}, 24) == null, "no resolution downgrade");
        check(Rates.select(desktop, new Mode[]{mode(8, 119.88012)}, 23.976).id == 8, "5:5 film");
        check(Rates.select(mode(9, 120), all, 24).id == 9, "no resync on 120");
        check(Rates.select(film, all, 48) == null, "no frame drops");
        check(Rates.select(mode(10, 100), all, 25).id == 10, "4:4 TV");
        for (double bad : new double[]{0, -1, 1, 20, 23.988, 23.8, 24.1, 27, 119.94, Double.NaN, Double.POSITIVE_INFINITY}) {
            check(Rates.select(desktop, all, bad) == null, "invalid " + bad);
        }
        Random random = new Random(11);
        for (int i = 0; i < 1000; i++) {
            double fps = new double[]{Rates.FILM, 24, 25, Rates.NTSC, 30, 50, 2 * Rates.NTSC, 60}[random.nextInt(8)];
            Mode[] options = new Mode[9];
            for (int j = 0; j < options.length; j++) options[j] = new Mode(1 + j,
                    random.nextBoolean() ? 3840 : 1920, 2160, (1 + random.nextInt(4)) * (random.nextBoolean() ? fps : 24));
            Mode m = Rates.select(desktop, options, fps);
            check(m == null || m.width == 3840 && m.height == 2160 && Rates.matches(m.hz, fps), "mode invariant");
        }
    }

    private static void pts() {
        Timeline d = new Timeline();
        for (double rate : new double[]{Rates.FILM, 24, 25, Rates.NTSC, 30, 2 * Rates.FILM, 48, 50, 2 * Rates.NTSC, 60, 100, 4 * Rates.NTSC, 120}) {
            for (long quantum : new long[]{1, 1000}) {
                d.reset();
                for (int i = 0; i < 550; i++) {
                    d.add(73000000000L + Math.round(i * 1e6 / rate / quantum) * quantum);
                    if (i > rate * 2.4) check(d.rate() == rate,
                            "timestamps " + rate + " quantum=" + quantum + " i=" + i + " got=" + d.rate());
                }
            }
        }
        d.reset();
        for (int i = 0; i < 20; i++) d.add(i * 40000L);
        check(d.rate() == 0, "short run");
        for (int i = 20; i < 80; i++) d.add(i * 40000L);
        check(d.rate() == 25, "stable sequence");
        d.add(70000000);
        check(d.rate() == 0, "seek clears estimate");
        for (int i = 1; i < 90; i++) d.add(70000000 + 20000L * i);
        check(d.rate() == 50, "new rate after seek");
        d.add(1);
        check(d.rate() == 0, "backwards jump");
        for (int i = 0; i < 180; i++) d.add((i / 2) * 82000L + (i % 2) * 32000L);
        check(d.rate() == 0, "irregular input");
    }

    private static void transitions() {
        SwitchGate gate = new SwitchGate(2750, 8000, 4500);
        long now = 0;
        for (; now < 3000; now += 500) check(gate.update(now, 24) == 0, "preview");
        check(gate.update(now, 24) == 24, "engage");
        for (int i = 1; i < 8; i++) check(gate.update(now += 500, 0) == 24, "buffering");
        for (int i = 0; i < 16; i++) check(gate.update(now += 500, 25) == 24, "change debounce");
        check(gate.update(now += 500, 25) == 25, "new programme");
        check(gate.update(now += 4500, 0) == 0, "stop");
        check(gate.update(now += 500, 24) == 0, "start again");
        check(gate.update(now += 9000, 24) == 0, "no decision after sleep");
        gate.reset();
        check(gate.update(now + 300, 0) == 0, "reset");
        check(gate.update(now + 500, 25, 2750) == 25, "continuous history");
        check(gate.update(now + 750, 24, 2750) == 25, "change needs longer history");
        check(gate.update(now + 1500, 24, 8000) == 24, "confirmed change");
    }

    public static void main(String[] args) {
        modes();
        pts();
        transitions();
        System.out.println("OK — " + checked + " assertions, mode selection, timestamps, transitions");
    }
}
