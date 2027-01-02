package dev.cadence.tv;

import dev.cadence.core.PrimeTabs;
import java.util.Arrays;
import java.util.List;

public final class PrimeMenuTests {
    private static final int PAPER = 0xfff0f3f6, INK = 0xff0a131f;
    private static final int[] PIXELS = new int[PrimeGrid.W * PrimeGrid.H];

    private static void check(boolean value, String what) {
        if (!value) throw new AssertionError(what);
    }

    private static void rect(int left, int top, int right, int bottom, int color) {
        for (int y = top; y < bottom; y++) {
            Arrays.fill(PIXELS, y * PrimeGrid.W + left, y * PrimeGrid.W + right, color);
        }
    }

    private static void icons(boolean expanded, boolean store) {
        Arrays.fill(PIXELS, INK);
        if (store) rect(24, 437, 183, 476, PAPER);
        int[] centers = expanded ? new int[]{312,360,408,456,504} : new int[]{321,360,397,436};
        for (int y : centers) for (int x = 40; x < 53; x += 5) {
            rect(x,y-6,x+2,y+7, store && y == 456 ? INK : PAPER);
        }
    }

    private static PrimeMenu rail(boolean store) {
        icons(true,store);
        PrimeMenu m = PrimeMenu.scan(PIXELS);
        check(m.expanded && m.rail && m.store == store && !m.top(), "expanded rail");
        return m;
    }

    private static PrimeMenu top(int selected) {
        icons(false,false);
        int[] bounds = {106,151,183,212,242,297,322,367,390,462,513,551,574,688};
        rect(490,42,491,62,PAPER);
        for (int i = 0; i < PrimeTabs.COUNT; i++) {
            int left = bounds[2*i], right = bounds[2*i+1];
            if (i == selected) {
                rect(left-8,37,right+8,67,i == PrimeTabs.PRIME ? 0xff0578ff : PAPER);
            }
            rect(left,46,right,56,i == selected && i != PrimeTabs.PRIME ? INK : PAPER);
        }
        PrimeMenu m = PrimeMenu.scan(PIXELS);
        check(m.rail && !m.expanded && m.top() && m.end == 853 && m.selected == selected,
                "tab " + selected + " was " + m.selected + " end " + m.end);
        return m;
    }

    private static void navigation() {
        PrimeNavigation nav = new PrimeNavigation(new PrimeTabs(true,13,5));
        check(nav.step(PrimeMenu.NONE,30) == 0, "profile screen");
        check(nav.step(top(0),100) == 1, "hidden Home starts movement");
        check(nav.step(top(0),250) == 0, "no repeat until focus changes");
        for (int i = 1; i < 5; i++) {
            check(nav.step(top(i),280+i*200) == 1, "reach chosen start over visible or hidden tabs");
        }
        check(nav.step(top(5),1300) == 0, "stop at Prime");
        check(nav.key(top(5),1,1500), "block right edge");
        check(!nav.key(top(5),-1,1600) && nav.step(top(4),1700) == 0, "let host handle adjacent move");
        check(!nav.key(top(4),-1,1800), "left to Films");
        check(nav.step(top(3),1900) == -1 && nav.step(top(2),2030) == -1, "two hidden tabs");
        check(nav.step(top(1),2150) == 0, "stop at Films");
        check(!nav.key(top(1),-1,2200) && nav.step(top(0),2300) == -1, "cross hidden Home");
        check(nav.step(rail(false),2450) == 0, "stop inside side rail");
        check(nav.step(top(0),2480) == 0, "do not rebound on the last Home animation frame");
        check(!nav.key(rail(false),2,2500), "down to store");
        check(nav.step(rail(true),2600) == 2 && nav.step(rail(true),2650) == 0, "one move past store");
        check(!nav.key(rail(false),-2,2800) && nav.step(rail(true),2950) == -2, "up past store");
        check(!nav.key(rail(false),1,3050) && nav.step(top(0),3200) == 1, "return via hidden Home");
        check(nav.step(top(0),7500) == 0, "abandon a move when focus is stuck");
        check(nav.step(top(0),8500) == 0, "no runaway navigation");
        PrimeNavigation plain = new PrimeNavigation(new PrimeTabs(false,64,0));
        check(!plain.key(rail(false),2,300) && plain.step(rail(true),500) == 0, "store independent of tab");
        check(plain.step(top(6),680) == -1, "do not strand focus on hidden Subscriptions");
    }

    private static PrimeMenu channel(int selected) {
        top(selected == 5 ? 5 : -1);
        rect(560,30,850,75,INK);
        if (selected == 6) rect(569,36,688,68,0xff242424);
        rect(582,45,675,59,PAPER);
        if (selected == 7) rect(689,36,839,68,PAPER);
        int bg = selected == 7 ? PAPER : INK, fg = selected == 7 ? INK : PAPER;
        for (int i = 0; i < 3; i++) {
            int x = 699 + (i % 2) * 9, y = 44 + (i / 2) * 9;
            rect(x,y,x+7,y+7,fg);
            rect(x+1,y+1,x+6,y+6,bg);
        }
        rect(708,56,715,57,fg);
        rect(711,53,712,60,fg);
        rect(725,46,830,58,fg);
        PrimeMenu m = PrimeMenu.scan(PIXELS);
        check(m.channelLeft == 566 && m.subscriptions == 699 && m.end > 839, "full translated bar");
        check(m.channelFocused == (selected == 6), "channel focus");
        check(m.selected == (selected == 7 ? 6 : selected == 5 ? 5 : -1), "identify rightmost tab");
        return m;
    }

    private static void shortcuts() {
        PrimeMenu prime = channel(5), station = channel(6), subs = channel(7);
        PrimeNavigation nav = new PrimeNavigation(new PrimeTabs(true,0,0));
        check(nav.key(prime,1,100), "filtered edge at Prime");
        check(nav.step(subs,240) == -1 && nav.step(station,490) == -1
                && nav.step(station,520) == 0 && nav.step(prime,710) == 0, "back past shortcut");
        nav = new PrimeNavigation(new PrimeTabs(false,64,0));
        check(!nav.key(prime,1,1400) && nav.step(station,1600) == 0, "let the user open a provider");
        check(nav.key(station,1,1800) && !nav.key(station,-1,2050), "hide only subscriptions");
    }

    private static void featured() {
        PrimeMenu movies = top(1);
        rect(98,314,102+72,324,0xffffd63e);
        check(PrimeGrid.scan(PIXELS,movies).size() == 1, "limited time sale without shopping bag");
        rect(98,314,174,324,INK);
        rect(602,405,616,408,PAPER);
        check(PrimeGrid.scan(PIXELS,movies).size() == 1, "rotating free trial promotion");
        rect(98,201,275,257,0xff0578ff);
        check(PrimeGrid.scan(PIXELS,movies).size() == 1, "blue sports logo below a missing wordmark");
        rect(100,105,143,115,0xff0578ff);
        check(PrimeGrid.scan(PIXELS,movies).isEmpty(), "keep included Prime presentation");
        PrimeMenu prime = top(5);
        rect(602,405,616,408,PAPER);
        check(PrimeGrid.scan(PIXELS,prime).isEmpty(), "do not infer an upsell from the Prime page");
        PrimeMenu expanded = top(-1);
        rect(626,534,640,537,PAPER);
        check(PrimeGrid.scan(PIXELS,expanded).get(0).focused, "focused promotion");
        rect(99,524,110,534,0xff0578ff);
        check(PrimeGrid.scan(PIXELS,expanded).isEmpty(), "focused included badge");
    }

    private static void bursts() {
        PrimeTabs t = new PrimeTabs(true, (1 << PrimeTabs.SPORT) | (1 << PrimeTabs.LIVE),0);
        PrimeFocus f = new PrimeFocus(t);
        PrimeMenu series = top(2), sport = top(3), live = top(4), prime = channel(5);
        check(f.frame(series,List.of(),100,102) == 0, "normal page");
        check(f.arrow(series,1,false,110), "accept one move from TV shows");
        for (int i = 0; i < 40; i++) {
            check(!f.arrow(series,1,true,112+i), "coalesce held key");
            check(f.blocksSelection(113+i), "ignore activation for every repeat");
        }
        check(f.frame(series,List.of(),145,195) == PrimeFocus.WAIT, "reject stale pre-move frame");
        check(f.frame(sport,List.of(),220,230) == 1, "skip sports");
        check(f.frame(sport,List.of(),338,345) == PrimeFocus.WAIT, "never paint outgoing sports");
        check(f.frame(live,List.of(),450,462) == 1 && f.blocksSelection(498), "skip live");
        check(f.frame(prime,List.of(),578,585) == PrimeFocus.WAIT, "do not trust first animation frame");
        check(f.frame(prime,List.of(),652,666) == 0 && f.takeQueued(prime,666) == 0, "no channel leak");
        check(!f.blocksSelection(681), "activation returns after accepted destination");
        check(!f.arrow(prime,1,false,712), "hide right edge");
        check(f.arrow(prime,-1,false,802), "left to TV shows");
        check(!f.arrow(prime,2,false,865), "defer down until TV shows");
        check(f.frame(live,List.of(),905,913) == -1, "skip live in reverse");
        check(f.frame(sport,List.of(),1009,1013) == -1, "skip sports in reverse");
        check(f.frame(series,List.of(),1110,1117) == PrimeFocus.WAIT, "settling on TV shows");
        check(f.frame(series,List.of(),1190,1192) == 0 && f.takeQueued(series,1192) == 2, "one pending arrow");
        check(f.blocksSelection(1195), "OK blocked during queued arrow");
        check(f.frame(top(-1),List.of(new PrimeGrid.Box(76,80,1204,490,true,true)),1315,1320) == 2,
                "move beyond paid hero without activating it");
        f.dismiss(1326);
        check(f.frame(PrimeMenu.NONE,List.of(),1460,1468) == PrimeFocus.WAIT, "wait on Back");
        check(f.frame(PrimeMenu.NONE,List.of(),1530,1540) == 0 && !f.busy(), "no queued motion after Back");
        f.reset();
        PrimeMenu rail = rail(false), store = rail(true);
        check(f.frame(rail,List.of(),1600,1610) == 0, "normal rail");
        check(f.arrow(rail,2,false,1620) && !f.arrow(rail,1,false,1625), "fast right held during rail move");
        check(f.frame(store,List.of(),1740,1748) == 2 && f.blocksSelection(1749), "pass Store first");
        check(f.frame(rail,List.of(),1860,1870) == PrimeFocus.WAIT, "rail settles");
        check(f.frame(rail,List.of(),1940,1950) == 0 && f.takeQueued(rail,1950) == 1, "enter visible page");
        f.reset();
        check(f.frame(store,List.of(),2110,2116) == 0 && f.blocksSelection(2120), "initial Store blocked");
        check(f.arrow(store,-2,false,2230), "arrow remains available on Store");
        f.reset();
        check(f.frame(series,List.of(),2300,2302) == 0 && f.blocksSelection(4000), "expired frame blocks OK");
        check(f.frame(series,List.of(),4100,4865) == 0 && !f.blocksSelection(5189),
                "stable tab on a busy TV remains reachable");
        check(f.blocksSelection(5470), "delayed tab still expires");
        f.reset();
        check(f.frame(top(-1),List.of(),6100,6865) == 0 && f.blocksSelection(6865),
                "a changing carousel must use a fresh sample");
    }

    private static void transitions() {
        PrimeFocus f = new PrimeFocus(new PrimeTabs(true,24,0));
        PrimeMenu series = top(2), sport = top(3), live = top(4), prime = channel(5);
        // Each hop completes on time although the full trip is well over
        // one step's deadline. A loaded TV may process a sample even later.
        check(f.frame(series,List.of(),100,102) == 0, "initial slow trip");
        check(f.arrow(series,1,false,110), "begin slow trip");
        check(f.frame(sport,List.of(),1050,1580) == 1, "late analysis still moves forward");
        check(f.frame(live,List.of(),2610,2670) == 1, "deadline renewed for second hop");
        check(f.frame(prime,List.of(),3490,3570) == PrimeFocus.WAIT, "Prime reached directly");
        check(f.frame(prime,List.of(),3670,3890) == 0 && !f.blocksSelection(3900), "stable destination");
        f.reset();
        check(f.frame(series,List.of(),100,102) == 0, "source before a stalled sample");
        check(f.arrow(series,1,false,110), "arrow before a stalled sample");
        check(!f.arrow(series,2,false,1560) && f.blocksSelection(1561), "stale tab cannot leak Down after timeout");
        check(f.frame(sport,List.of(),1200,1610) == 1, "continue after late sample");
        check(f.frame(live,List.of(),1880,1950) == 1, "skip live after timeout");
        check(f.frame(prime,List.of(),2180,2250) == PrimeFocus.WAIT, "settle after timeout");
        check(f.frame(prime,List.of(),2380,2450) == 0 && f.takeQueued(prime,2450) == 0,
                "expired Down is not replayed");
        f.reset();
        check(f.frame(series,List.of(),100,102) == 0, "source tab");
        check(f.arrow(series,1,false,110), "start horizontal move");
        check(!f.arrow(series,2,false,130), "queue Down");
        for (int i = 250; i < 870; i += 110) {
            check(f.frame(series,List.of(),i,i+7) == PrimeFocus.WAIT && f.blocksSelection(i+8),
                    "late outgoing tab does not accept a queued arrow");
        }
        check(f.frame(sport,List.of(),970,980) == 1, "late Sports");
        check(f.frame(PrimeMenu.NONE,List.of(),1090,1100) == PrimeFocus.WAIT,
                "partial frame while skipping");
        check(!f.arrow(series,1,true,1120), "held key during interruption");
        check(f.frame(live,List.of(),1240,1260) == 1, "late Live TV");
        check(f.frame(prime,List.of(),1370,1380) == PrimeFocus.WAIT, "recheck destination");
        check(f.frame(live,List.of(),1470,1490) == PrimeFocus.WAIT, "ignore outgoing Live TV");
        check(f.frame(prime,List.of(),1570,1580) == 0 && f.takeQueued(prime,1580) == 2,
                "release Down on Prime only");
        f.reset();
        rail(false);
        rect(24,389,183,428,PAPER);
        for (int x = 40; x < 53; x += 5) rect(x,402,x+2,415,INK);
        PrimeMenu library = PrimeMenu.scan(PIXELS);
        check(library.expanded && library.railIndex == 2, "detect current side item");
        f.frame(library,List.of(),1650,1660);
        check(f.arrow(library,2,false,1700) && !f.arrow(library,1,false,1740), "queue Right");
        for (int i = 1800; i <= 2010; i += 75) {
            check(f.frame(library,List.of(),i,i+8) == PrimeFocus.WAIT, "do not re-enter old rail item");
        }
        check(f.frame(rail(true),List.of(),2120,2130) == 2 && f.blocksSelection(2140),
                "skip Store even when delayed");
        check(f.frame(PrimeMenu.NONE,List.of(),2290,2300) == PrimeFocus.WAIT,
                "keep guard during rail animation");
        f.dismiss(2310);
        check(f.frame(PrimeMenu.NONE,List.of(),2500,2510) == PrimeFocus.WAIT &&
                f.frame(PrimeMenu.NONE,List.of(),2600,2610) == 0 && !f.blocksSelection(2630),
                "Back always releases the guard");
    }

    private static void presentation() {
        PrimeReflow renderer = new PrimeReflow();
        PrimeTabs t = new PrimeTabs(true,24,0);
        PrimeMenu prime = channel(5);
        int[] source = PIXELS.clone();
        renderer.compose(PIXELS,prime,List.of(),t);
        boolean logo = false;
        for (int y = 0; y < 82; y++) for (int x = 0; x < PrimeGrid.W; x++) {
            int c = PIXELS[y * PrimeGrid.W + x];
            if (x >= 448 || y < 34 || y >= 70) check(c == INK,"no backdrop or old tabs");
            if (x >= 300 && x < 446 && c == 0xff0578ff) logo = true;
        }
        check(logo,"preserve the original Prime mark");
        check(PIXELS[436 * PrimeGrid.W + 45] == INK && PIXELS[397 * PrimeGrid.W + 45] == PAPER,
                "remove Store and keep bookmark");
        check(source[436 * PrimeGrid.W + 45] == PAPER, "test covers the actual Store slot");
        // The menu surface sits above an independent moving trailer.
        top(-1);
        for (int i = 0; i < PIXELS.length; i++) if (PIXELS[i] == INK) PIXELS[i] = 0;
        PrimeMenu preview = PrimeMenu.scan(PIXELS);
        check(preview.top() && preview.selected == -1, "transparent menu");
        renderer.compose(PIXELS,preview,List.of(),t);
        check(PIXELS[48*PrimeGrid.W+430] == 0 && PIXELS[436*PrimeGrid.W+45] == 0,
                "no full-width opaque background over a trailer");
        PrimeMenu movies = top(1);
        rect(86,85,1279,413,0xff990044);
        rect(98,314,174,324,0xffffd63e);
        rect(96,448,352,592,0xff117766);
        List<PrimeGrid.Box> before = PrimeGrid.scan(PIXELS,movies);
        check(PrimeReflow.hero(before), "hero identified");
        renderer.compose(PIXELS,movies,before,t);
        for (int c : PIXELS) check(c != 0xff990044 && c != 0xffffd63e, "no offer hero or sale label");
        check(PIXELS[152 * PrimeGrid.W+116] == 0xff117766, "shelf rises to the area below tabs");
        PrimeMenu side = rail(false);
        rect(85,442,168,470,0xffcc4477);
        rect(85,494,164,519,0xff226633);
        renderer.compose(PIXELS,side,List.of(),t);
        check(PIXELS[454*PrimeGrid.W+95] == 0xff226633 && PIXELS[506*PrimeGrid.W+95] == INK,
                "remove expanded Store and close the gap");
    }

    public static void main(String[] args) {
        check(PrimeMenu.scan(null) == PrimeMenu.NONE && PrimeMenu.scan(new int[32]) == PrimeMenu.NONE,
                "bad frame");
        check(PrimeMenu.scan(PIXELS) == PrimeMenu.NONE, "empty surface");
        top(-1);
        rect(489,40,492,64,INK);
        check(!PrimeMenu.scan(PIXELS).top(), "no bar without divider");
        navigation();
        shortcuts();
        bursts();
        transitions();
        presentation();
        featured();
        System.out.println("PASS — Prime tabs, startup, rail, focus transitions and timeout");
    }
}
