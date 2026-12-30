package dev.cadence.companion;

import dev.cadence.companion.ProfileRules.Choice;
import dev.cadence.companion.ProfileRules.Gate;
import dev.cadence.core.Rates;
import dev.cadence.core.Rates.Mode;
import java.util.List;

public final class ProfileTests {
    private static int checked;
    private static void check(boolean ok, String why) {
        checked++;
        if (!ok) throw new AssertionError(why);
    }

    private static Mode mode(int id, double rate) { return new Mode(id, 3840, 2160, rate); }

    public static void main(String[] args) {
        for (int i = 0; i < Targets.IDS.length; i++) {
            String pkg = Targets.IDS[i];
            check(ProfileRules.app(new StringBuilder(pkg)) == i, "package name");
            check(ProfileRules.app("other." + pkg) == -1, "prefix");
            check(ProfileRules.app(pkg + ".other") == -1, "suffix");
        }
        check(ProfileRules.app(null) == -1 && ProfileRules.app("") == -1, "unknown");
        String self = "dev.cadence.companion";
        for (int current = -1; current < Targets.IDS.length; current++) {
            check(ProfileRules.foreground(new StringBuilder(self), self, current) == current, "late chooser event");
            check(ProfileRules.foreground(Targets.IDS[1], self, current) == 1, "switch player");
            check(ProfileRules.foreground("launcher", self, current) == -1, "exit to launcher");
            check(ProfileRules.foreground(null, self, current) == -1, "unknown window");
        }
        for (String invalid : new String[]{null, "", "NaN", "Infinity", "0", "24.03", "-1", "other"}) {
            check(ProfileRules.parse(invalid) == ProfileRules.OFF, "invalid saved setting");
        }
        for (double fps : new double[]{0,ProfileRules.ASK,Rates.FILM,24,25,30,Rates.NTSC,50,2*Rates.NTSC,60}) {
            check(ProfileRules.parse(ProfileRules.encode(fps)) == fps, "roundtrip " + fps);
        }
        Mode normal = mode(1, 60), film = mode(2, Rates.FILM), cinema = mode(3, 24), europe = mode(4, 50);
        Mode[] all = {normal, film, cinema, europe, new Mode(5, 1920, 1080, 59.94)};
        List<Choice> choices = ProfileRules.supported(normal, all, true);
        check(choices.size() == 4, "only useful 4K choices");
        check(choices.get(0).target == film && choices.get(0).description().startsWith("23.976"), "film in English");
        dev.cadence.copy.Words.use(java.util.Map.of("On", "Oui"));
        check(choices.get(0).description().startsWith("23,976"), "film in French");
        dev.cadence.copy.Words.use(java.util.Collections.emptyMap());
        check(choices.get(1).target == cinema && choices.get(1).fps == 24, "integer cinema");
        check(choices.get(2).target == europe && choices.get(2).fps == 25, "25 on 50");
        check(choices.get(3).target == europe && choices.get(3).fps == 50, "50 on 50");
        check(ProfileRules.supported(normal, all, false).size() == 6, "fixed profile includes baseline");
        check(ProfileRules.supported(normal, new Mode[]{normal}, true).isEmpty(), "avoid pointless panel");
        Gate gate = new Gate();
        check(gate.tick(0, true, false) == Gate.NONE, "opening without audio");
        check(gate.tick(4000, true, true) == Gate.NONE, "audio starts");
        check(gate.tick(7100, true, false) == Gate.NONE, "short sound ignored");
        check(gate.tick(7400, true, true) == Gate.NONE, "restart");
        check(gate.tick(10599, true, true) == Gate.NONE, "debounce");
        check(gate.tick(10600, true, true) == Gate.START, "playback");
        for (int i = 1; i < 80; i++) check(gate.tick(10600 + 550L * i, true, true) == Gate.NONE, "single offer");
        check(gate.tick(56000, true, false) == Gate.NONE, "pause");
        check(gate.tick(70000, true, true) == Gate.NONE, "short pause");
        check(gate.tick(75000, true, false) == Gate.NONE, "pause again");
        check(gate.tick(89999, true, false) == Gate.NONE, "hold");
        check(gate.tick(90000, true, false) == Gate.STOP, "release");
        check(gate.tick(90100, true, true) == Gate.NONE, "new signal");
        check(gate.tick(93500, true, true) == Gate.START, "new programme");
        gate.reset();
        check(gate.tick(140000, false, false) == Gate.NONE, "launch");
        check(gate.tick(141000, false, false) == Gate.START, "app policy without audio");
        check(gate.tick(190000, false, false) == Gate.NONE, "app policy stays active");
        gate.reset();
        check(gate.tick(191000, true, false) == Gate.NONE, "exit reset");
        System.out.println("OK — " + checked + " assertions, app identities, triggers, available modes, expiry");
    }
}
