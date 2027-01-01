package dev.cadence.tv;

import dev.cadence.core.PrimeTabs;

public final class PrimeStartTests {
    private static void check(boolean value, String what) {
        if (!value) throw new AssertionError(what);
    }

    private static void playback() {
        PrimeStart start = new PrimeStart();
        check(start.ended() && start.offer(3000) == 0, "fullscreen trailer without a programme");
        start.buffer(4100);
        long first = start.offer(4150);
        check(first != 0 && start.canRequest(first, 4218), "view expands after metadata");
        check(start.offer(4240) == 0, "duplicate metadata for another variant");
        check(start.canRequest(first, 4410) && !start.canRequest(first, 4600), "delayed UI callback");
        start.play();
        check(start.open(first) && !start.canRequest(first, 4200), "no live mode change");
        start.buffer(5200);
        check(start.offer(5260) == 0, "seek or rebuffer");
        start.stop();
        check(start.ended() && !start.open(first), "stop");
        start.buffer(6000);
        long retry = start.offer(6090);
        check(retry != 0 && retry != first && start.open(retry), "next attempt");
        start.stop();
        check(!start.canRequest(retry,6091), "error invalidates outstanding work");
        start.buffer(8000);
        check(start.offer(24000) == 0, "stale buffer");
        start.stop();
        start.play();
        check(start.offer(24900) == 0, "a late format must never cause a switch");
    }

    private static void tabs() {
        int sub = 1 << PrimeTabs.SUBSCRIPTIONS;
        PrimeTabs off = new PrimeTabs(false, 0, PrimeTabs.PRIME);
        check(!off.enabled() && off.start == PrimeTabs.HOME && off.visible(6), "unmodified menu");
        check(!new PrimeTabs(false, sub, 0).visible(6), "independent subscriptions");
        PrimeTabs custom = new PrimeTabs(true, 1 | (1 << 2) | (1 << 3), PrimeTabs.PRIME);
        check(custom.hidden == 13 + sub && !custom.visible(6) && !custom.visible(0), "forced subscriptions");
        check(custom.start == 5 && custom.next(1,1) == 4 && custom.next(4,-1) == 1, "skip several");
        check(custom.next(5,1) == -1 && custom.next(1,-1) == -1, "edges");
        check(custom.needsChoice(5) && !custom.needsChoice(4), "choose another opening tab");
        for (int mask = 0; mask <= PrimeTabs.ALL; mask++) {
            for (int page = -1; page <= PrimeTabs.COUNT; page++) {
                for (boolean filter : new boolean[]{true,false}) {
                    PrimeTabs t = new PrimeTabs(filter,mask,page);
                    check(t.visible(t.start) && t.hidden != PrimeTabs.ALL, "always a visible start page");
                    check(!filter || !t.visible(6), "filter wins");
                    if (t.visible(0)) check(t.start == 0, "Home when enabled");
                }
            }
        }
    }

    private static void previews() {
        PrimeStart start = new PrimeStart();
        start.primeBuffer(3000);
        check(start.preview() && start.offer(3020) == 0, "Live TV focus buffers a full-window preview");
        start.play();
        check(start.preview() && !start.ended(), "preview does not end a real media session");
        start.input(true,3200);
        check(!start.preview(), "stop following the menu when the user selects");
        start.primeBuffer(3210);
        check(start.offer(3220) == 0, "a click cannot promote an existing preview");
        start.stop();
        start.input(true,4000);
        start.input(false,4200);
        start.primeBuffer(4250);
        check(start.offer(4260) == 0, "navigation invalidates selection");
        start.stop();
        start.input(true,5100);
        start.primeBuffer(8300);
        check(start.offer(8310) == 0, "profile selection cannot arm a later trailer");
        start.stop();
        start.input(true,9100);
        start.primeBuffer(9290);
        long first = start.offer(9310);
        check(!start.preview() && start.canRequest(first,9330), "explicit Resume");
        start.input(false,9340);
        check(!start.canRequest(first,9350), "navigation cancels an outstanding request");
        start.stop();
        start.primeBuffer(9400);
        check(start.offer(9410) == 0, "one press cannot arm another session");
        start.stop();
        start.input(true,9600);
        start.reset();
        start.primeBuffer(9700);
        check(start.offer(9710) == 0, "leaving the activity forgets input");
    }

    private static void earlyVariant() {
        PrimeStart start = new PrimeStart();
        start.remember(24, 50);
        check(start.primeBuffer(70) == 0 && start.offer(71) == 0, "preview metadata without input");
        start.stop();
        start.input(true, 100);
        start.remember(24, 333);
        check(start.offer(340) == 0, "a number alone cannot trigger a request");
        check(start.primeBuffer(410) == 24, "selected variant before BUFFERING");
        long first = start.offer(410);
        check(start.canRequest(first, 418) && start.primeBuffer(420) == 0, "one request per selection");
        start.play();
        check(!start.canRequest(first, 421), "playing cancels a posted request");
        start.stop();
        start.input(true, 450);
        start.primeBuffer(470);
        long queued = start.offer(490);
        check(start.canRequest(queued, 505), "waiting for the trailer surface to expand");
        start.configured();
        check(!start.canRequest(queued, 513) && start.offer(514) == 0, "configured before fullscreen");
        start.stop();
        for (int reason = 0; reason < 7; reason++) {
            start.input(true, 1000);
            start.remember(25, 1150);
            switch (reason) {
                case 0: start.input(false, 1160); break;
                case 1: start.remember(24, 1160); break;
                case 2: start.stop(); break;
                case 3: start.input(true, 1180); break;
                case 4: start.reset(); break;
                case 5: start.play(); break;
                default: start.remember(25, 1370); break;
            }
            check(start.primeBuffer(reason == 6 ? 1371 : 1200) == 0, "discard stale variant " + reason);
            start.stop();
        }
    }

    private static void interruptions() {
        PrimeStart start = new PrimeStart();
        for (int reason = 0; reason < 3; reason++) {
            start.input(true, 1000);
            if (reason != 0) start.remember(24, 1100);
            if (reason == 2) start.stop();
            else start.configured();
            start.remember(24,1150);
            check(start.primeBuffer(1160) == 0 && start.offer(1170) == 0,
                    "decoder or stop before buffering " + reason);
            start.stop();
        }
        for (boolean select : new boolean[]{false,true}) {
            start.input(true,2000);
            start.primeBuffer(2010);
            long token = start.offer(2020);
            check(start.canRequest(token,2030), "initial request");
            start.input(select,2040);
            start.primeBuffer(2050);
            check(!start.canRequest(token,2060) && start.offer(2060) == 0,
                    "a repeated buffering signal must not revive the request");
            start.stop();
        }
        start.input(true,3000);
        start.stop();
        start.remember(24,3100);
        check(start.primeBuffer(3120) == 24 && start.canRequest(start.offer(3120),3130),
                "idle notification before selection metadata");
    }

    private static void display() {
        DisplayWait wait = new DisplayWait(1000);
        check(wait.sample(1001,true) == DisplayWait.WAIT, "one matching frame");
        check(wait.sample(3500,false) == DisplayWait.WAIT, "animation returns to menu mode");
        check(wait.sample(3550,true) == DisplayWait.WAIT, "mode reported again");
        check(wait.sample(6149,true) == DisplayWait.WAIT, "count only uninterrupted stable time");
        check(wait.sample(6150,true) == DisplayWait.READY, "HDMI has settled");
        wait = new DisplayWait(1200);
        check(wait.sample(7399,false) == DisplayWait.WAIT, "slow mode change");
        check(wait.sample(7400,true) == DisplayWait.TIMEOUT, "too late to settle before the deadline");
        check(new DisplayWait(600).sample(40,true) == DisplayWait.TIMEOUT, "clock reset");
        check(Math.abs(dev.cadence.core.Rates.canonical(23.97) - 24000.0 / 1001.0) < .001,
                "fractional metadata from both services");
    }

    public static void main(String[] args) {
        playback();
        previews();
        earlyVariant();
        interruptions();
        tabs();
        display();
        System.out.println("PASS — early fullscreen gating, retries and every Prime menu combination");
    }
}
