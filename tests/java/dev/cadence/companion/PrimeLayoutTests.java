package dev.cadence.companion;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

public final class PrimeLayoutTests {
    private static final String BASE = "SurfaceView - com.amazon.amazonvideo.livingroom/com.amazon.ignition.IgnitionActivity#";
    private static final String MENU = BASE + 0, VIDEO = BASE + 1;
    private static final long SECOND = 1_000_000_000L;
    private static int assertions;

    private static void verify(boolean ok) {
        if (!ok) throw new AssertionError("Prime layer test " + (assertions + 1));
        assertions++;
    }

    private static Set<String> names(String... values) {
        return new LinkedHashSet<>(Arrays.asList(values));
    }

    private static void record(PrimeLayout pair, String name, int z, int x, int y, int w, int h) {
        pair.accept("+ BufferQueueLayer (" + name + ")");
        pair.accept("  Region visibleRegion");
        pair.accept("      layerStack=   0, z=     " + z + ", pos=(" + x + "," + y + "), size=( "
                + w + ",  " + h + "), crop=[  0,   0, " + w + ", " + h + "]");
    }

    public static void main(String[] args) {
        PrimeLayout pair = new PrimeLayout();
        Set<String> single = names(MENU);
        verify(!pair.select(single,false) && single.isEmpty());
        verify(!pair.begin(SECOND));
        Set<String> two = names(VIDEO, MENU);
        verify(pair.select(two, true) && two.equals(names(VIDEO)));
        verify(pair.begin(SECOND));
        record(pair,MENU,-1,0,0,1280,720);
        record(pair,VIDEO,-2,384,48,896,407);
        pair.finish(SECOND,true);
        verify(pair.preview());
        verify(!pair.begin(2 * SECOND));
        verify(pair.begin(3 * SECOND));
        record(pair,MENU,-1,0,0,1280,720);
        record(pair,VIDEO,-2,0,90,1280,540);
        pair.finish(3 * SECOND,true);
        verify(!pair.preview());
        verify(pair.begin(10 * SECOND));
        record(pair,VIDEO,-2,96,168,682,384);
        record(pair,MENU,-1,0,0,1280,720);
        pair.finish(10 * SECOND,false);
        verify(!pair.preview());
        verify(!pair.begin(12 * SECOND));
        verify(!pair.select(names(),false));
        verify(pair.select(names(MENU,VIDEO),true) && pair.begin(12 * SECOND));
        record(pair,VIDEO,-2,96,168,682,384);
        record(pair,MENU,-1,0,0,1280,720);
        pair.finish(12 * SECOND,true);
        verify(pair.preview());
        verify(!pair.select(names("SurfaceView - com.netflix.ninja/.Player#1", MENU),true));
        verify(!pair.preview());
        verify(pair.select(names(MENU,VIDEO),true) && pair.begin(13 * SECOND));
        record(pair, VIDEO + "0", -2, 384,48,896,407);
        record(pair,MENU,-1,0,0,1280,720);
        pair.finish(13 * SECOND,true);
        verify(!pair.preview());
        single = names(MENU);
        verify(!pair.select(single,true) && single.size() == 1);
        verify(pair.select(names(VIDEO,MENU),true) && pair.begin(14 * SECOND));
        record(pair,MENU,-1,0,0,1280,720);
        record(pair,VIDEO,-2,0,0,640,360);
        pair.finish(14 * SECOND,true);
        verify(!pair.preview()); // Buffer resolution alone is not evidence of a preview.
        System.out.println("OK — " + assertions + " contrôles des surfaces de menu Prime");
    }
}
