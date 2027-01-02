package dev.cadence.tv;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Synthetic patterns only. No account data, artwork or captures in source or test resources. */
public final class PrimeGridTests {
    private static final int GOLD = 0xfff8d545, INK = 0xff090f17, WHITE = 0xfff6f7fa;
    private static final int W = PrimeGrid.W, H = PrimeGrid.H;
    private static final int[] menu = new int[W * H];

    private static void rect(int left, int top, int width, int height, int color) {
        for (int y = Math.max(0, top); y < Math.min(top + height, H); y++) {
            Arrays.fill(menu, W * y + left, W * y + left + width, color);
        }
    }

    private static void badge(int x, int y, int size) {
        int half = size / 2;
        rect(x - half + 1, y - 2, 2 * half - 1, half + 2, GOLD);
        rect(x - 2, y - half, 5, 1, GOLD);
        rect(x - 2, y - half + 1, 1, half - 3, GOLD);
        rect(x + 2, y - half + 1, 1, half - 3, GOLD);
    }

    private static void require(boolean actual, String note) {
        if (!actual) throw new AssertionError(note);
    }

    private static List<PrimeGrid.Box> scan() { return PrimeGrid.scan(menu); }

    private static void basic() {
        require(PrimeGrid.scan(null).isEmpty(), "null");
        require(PrimeGrid.scan(new int[W]).isEmpty(), "shape");
        Arrays.fill(menu, INK);
        require(scan().isEmpty(), "empty");
        rect(96, 408, 256, 144, GOLD);
        rect(374, 408, 256, 144, WHITE);
        require(scan().isEmpty(), "yellow art");
        Arrays.fill(menu, INK);
        rect(104, 529, 13, 12, GOLD);
        require(scan().isEmpty(), "no handle");
        Arrays.fill(menu, INK);
        badge(282, 534, 14);
        require(scan().isEmpty(), "wrong position");
        badge(110, 534, 14);
        List<PrimeGrid.Box> r = scan();
        require(r.size() == 1, "one marked item");
        PrimeGrid.Box box = r.get(0);
        require(box.contains(96, 408) && box.contains(351, 551) && !box.contains(353, 535)
                && !box.contains(100, 403) && !box.focused && !box.detail, "card geometry");
        badge(104, 317, 11);
        require(scan().size() == 1, "no synopsis without selected offer");
        rect(100, 403, 243, 2, WHITE);
        r = scan();
        require(r.size() == 2 && r.get(0).focused && r.get(1).detail && !r.get(1).focused, "synopsis");
        badge(387, 534, 14);
        badge(665, 534, 14);
        badge(942, 534, 14);
        badge(1219, 534, 14);
        r = scan();
        require(r.size() == 6 && r.get(4).right == W, "clipped trailing tile");
        for (int row = 1; row <= 3; row++) {
            for (int col = 0; col < 6; col++) rect(118 + col * 44,119 + row * 45,4,10,WHITE);
        }
        r = scan();
        require(r.size() == 6 && r.get(0).focused && r.get(2).contains(900,410)
                && r.get(5).detail, "sports synopsis must not turn a five-card row into search results");
        rect(97,571,51,12,WHITE);
        rect(97,591,72,8,0xffa0a0a0);
        r = scan();
        require(r.get(0).contains(110,599) && !r.get(0).contains(110,616)
                && !r.get(1).contains(398,599), "mask only the paid card's caption");
        rect(1206,573,29,9,0xffa0a0a0);
        require(!scan().get(4).contains(1279,599), "a single line is not a match listing");
        rect(1206,592,30,9,0xff464646);
        r = scan();
        require(r.get(4).contains(1279,599) && !r.get(4).contains(1206,610)
                && !r.get(3).contains(1049,599), "faded match caption at the right edge");
        rect(1206,563,23,2,WHITE);
        require(!scan().get(4).contains(1279,599), "keep a clipped next row clear");
        Arrays.fill(menu, INK);
        badge(204, 518, 12);
        require(scan().size() == 1 && scan().get(0).left == 191, "ranked tile");
        Arrays.fill(menu, INK);
        badge(514, 511, 14);
        require(scan().size() == 1 && scan().get(0).top < 170, "portrait tile");
        Arrays.fill(menu, INK);
        badge(102, 530, 11);
        require(scan().isEmpty(), "standalone badge");
        rect(102, 447, 118, 48, WHITE);
        r = scan();
        require(r.size() == 1 && r.get(0).detail && r.get(0).focused, "featured action");
        Arrays.fill(menu, 0xff558aa2);
        badge(110, 534, 14);
        require(scan().isEmpty(), "no gutters");
        Arrays.fill(menu, 0x00f8d545);
        require(scan().isEmpty(), "transparent");
    }

    private static void search() {
        Arrays.fill(menu, INK);
        for (int row = 0; row < 5; row++) {
            for (int col = 0; col < 6; col++) rect(118 + col * 44,119 + row * 45,4,10,WHITE);
        }
        badge(422, 464, 14);
        badge(698, 632, 14);
        badge(974, 632, 14);
        badge(1250, 632, 14);
        rect(413,333,242,2,WHITE);
        badge(416,209,11);
        List<PrimeGrid.Box> r = scan();
        require(r.size() == 5 && r.get(0).focused && r.get(4).detail && r.get(4).contains(423,210),
                "four search results and focused price");
        for (PrimeGrid.Box box : r) require(!box.contains(339,205), "keep search keyboard clear");
        rect(412,333,245,2,INK);
        require(scan().size() == 4, "keep synopsis after leaving the offer");
        Arrays.fill(menu, INK);
        for (int row = 0; row < 5; row++) {
            for (int col = 0; col < 6; col++) rect(118 + col * 44,119 + row * 45,4,10,WHITE);
        }
        for (int x : new int[]{420,665,910,1155}) badge(x,402,12);
        r = scan();
        require(r.size() == 4 && r.get(1).left == 652 && r.get(3).left == 1142, "Discover width");
    }

    private static void arrangement() {
        PrimeReflow renderer = new PrimeReflow();
        dev.cadence.core.PrimeTabs tabs = new dev.cadence.core.PrimeTabs(true,0,0);
        int red = 0xff762635, green = 0xff21855a, blue = 0xff3866aa;
        for (int mask = 1; mask < 32; mask++) {
            Arrays.fill(menu,INK);
            int i = 0, dest = 0;
            int[] columns = {96,373,651,928,1205};
            for (int x : columns) {
                boolean paid = (mask & 1 << i) != 0;
                rect(x,408,Math.min(W-x,256),144,paid ? red : (green+i));
                if (paid) badge(x+14,534,14);
                i++;
            }
            List<PrimeGrid.Box> before = scan();
            require(before.size() == Integer.bitCount(mask),"detected badges");
            renderer.compose(menu,PrimeMenu.NONE,before,tabs);
            for (i = 0; i < columns.length; i++) {
                if ((mask & 1 << i) != 0) continue;
                require(menu[W*437+columns[dest++]+35] == green+i,"keep card order");
            }
            for (int c : menu) require(c != red && c != GOLD,"no paid tile, clipped card or remnant");
        }
        Arrays.fill(menu,INK);
        for (int y = 0; y < 5; y++) {
            for (int x = 0; x < 6; x++) rect(118+x*44,119+y*45,4,10,WHITE);
        }
        rect(408,338,256,144,red);
        badge(422,464,14);
        rect(684,338,256,144,green);
        rect(960,338,256,144,blue);
        rect(408,506,256,144,blue);
        int[] source = menu.clone();
        renderer.compose(menu,PrimeMenu.NONE,scan(),tabs);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < 398; x++) require(menu[y*W+x] == source[y*W+x],"preserve search input");
        }
        require(menu[W*402+458] == green && menu[W*402+728] == blue &&
                menu[W*599+458] == blue,"compact only the matching search row");
        Arrays.fill(menu,INK);
        rect(96,408,256,144,red);
        badge(110,534,14);
        rect(97,571,51,12,WHITE);
        rect(97,591,72,8,0xffa0a0a0);
        rect(373,408,256,144,green);
        rect(378,571,68,12,blue);
        renderer.compose(menu,PrimeMenu.NONE,scan(),tabs);
        require(menu[W*575+112] == blue && menu[W*592+130] != 0xffa0a0a0,
                "move match caption and remove paid schedule");
    }

    private static void retainedPlayer() {
        Arrays.fill(menu, INK);
        badge(110, 278, 14);
        require(!PrimeGrid.hasMarkedRow(scan()), "single offer with retained player");
        badge(387, 582, 14);
        require(!PrimeGrid.hasMarkedRow(scan()), "offers in different rows");
        badge(1219, 278, 14);
        require(!PrimeGrid.hasMarkedRow(scan()), "clipped trailing tile is not evidence");
        badge(665, 279, 14);
        require(PrimeGrid.hasMarkedRow(scan()), "two cards aligned after an idle preview");
        List<PrimeGrid.Box> summary = List.of(new PrimeGrid.Box(80, 86, 1200, 475, true, true),
                new PrimeGrid.Box(95, 406, 258, 148, true, false));
        require(!PrimeGrid.hasMarkedRow(summary), "details cannot confirm a row");
    }

    private static List<PrimeGrid.Box> atFocus(int color) {
        Arrays.fill(menu,INK);
        rect(96,408,256,144,color);
        rect(100,403,243,2,WHITE);
        badge(110,534,14);
        List<PrimeGrid.Box> boxes = scan();
        require(boxes.size() == 1 && boxes.get(0).focused, "marked card under the fixed ring");
        return boxes;
    }

    private static void scrolling() {
        PrimeFocus f = new PrimeFocus(new dev.cadence.core.PrimeTabs(true,0,0));
        PrimeMenu m = PrimeMenu.NONE;
        List<PrimeGrid.Box> first = atFocus(0xff524439), next = atFocus(0xffdfc5ae);
        require(f.frame(m,first,10,14) == 0 && f.blocksSelection(20),"paid card cannot be opened");
        require(f.arrow(m,1,false,25),"allow user movement on shelf");
        require(f.frame(m,first,260,266) == PrimeFocus.WAIT,"ignore stale highlight");
        require(f.frame(m,next,370,381) == PrimeFocus.WAIT,"a single changed frame is not a new tile");
        require(f.frame(m,next,475,480) == 1,"skip next stable marked tile in fixed focus");
        require(f.blocksSelection(530),"do not forward OK during scrolling");
        require(f.frame(m,List.of(),630,635) == PrimeFocus.WAIT,"wait for included tile");
        require(f.frame(m,List.of(),732,741) == PrimeFocus.WAIT,"confirm leaving paid row");
        require(f.frame(m,List.of(),914,922) == 0 && !f.blocksSelection(925),"release before another press");
        f.reset();
        require(f.frame(m,first,10,16) == 0 && f.arrow(m,-1,false,30),"left at the shelf edge");
        require(f.frame(m,next,300,330) == PrimeFocus.WAIT,"ignore one changed frame");
        require(f.frame(m,first,420,436) == PrimeFocus.WAIT,"outgoing tile returned");
        require(f.frame(m,first,730,745) == PrimeFocus.WAIT,"same offer at edge");
        require(f.frame(m,first,844,855) == 0 && f.blocksSelection(855) && !f.busy(),"no runaway scroll");
        require(f.frame(m,first,1100,1110) == 0 && f.blocksSelection(1190),"unchanged edge cannot trigger a new move");
    }

    private static void bounds() {
        Random random = new Random(276);
        for (int attempt = 0; attempt < 50; attempt++) {
            Arrays.fill(menu, INK);
            for (int column : new int[]{110, 204, 387, 548, 1236, 1219, 514, 127}) {
                int y = attempt <= 20 ? attempt : H - attempt + 20;
                badge(column, y, 14);
            }
            for (PrimeGrid.Box b : scan()) {
                require(b.left >= 0 && b.top >= 0 && b.right <= W && b.bottom <= H, "bounds");
            }
        }
        for (int i = 0; i < 10; i++) {
            for (int j = 0; j < menu.length; j++) menu[j] = 0xff000000 | random.nextInt(0x1000000);
            require(scan().isEmpty(), "random noise");
        }
    }

    public static void main(String[] args) {
        basic();
        search();
        arrangement();
        scrolling();
        retainedPlayer();
        bounds();
        System.out.println("PASS — Prime menu markers, focus, clipping, negatives and bounds");
    }
}
