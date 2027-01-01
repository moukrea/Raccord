package dev.cadence.tv;

/**
 * One opportunity per programme, between a new media session buffering and decoder startup.
 * Prime's Live TV tab can start buffering on focus with a full-size surface. Only a
 * recent Play / Select gesture, with no intervening navigation, can arm that session.
 * Access under Playback's monitor only. No Android types so recorded event orders can be tested.
 */
final class PrimeStart {
    private static final long MAX_BUFFERING_MS = 15000;
    private static final long MAX_DISPATCH_MS = 440;
    private static final long SELECT_MS = 3000;
    // Prime sometimes reports the selected variant one callback before BUFFERING.
    private static final long EARLY_RATE_MS = 220;
    private long observed;
    private double pending;
    private long selectedAt = -1;
    private long epoch;
    private long since, dispatched = -1;
    private boolean buffering, tried, playing, preview, ended = true;

    void input(boolean select, long now) {
        pending = 0;
        selectedAt = select && ended ? now : -1;
        if (select) preview = false;
        if (!ended) {
            // A second gesture invalidates the first one, even if the player
            // immediately sends BUFFERING again for the same session.
            buffering = false;
            tried = true;
            dispatched = -1;
        }
    }

    private boolean recentSelection(long now) {
        return selectedAt >= 0 && now >= selectedAt && now - selectedAt <= SELECT_MS;
    }

    // No action until the session confirms BUFFERING. Ignore conflicting variants.
    void remember(double rate, long now) {
        if (!ended || !recentSelection(now)) return;
        if (pending == 0) observed = now;
        pending = pending == 0 || pending == rate ? rate : -1;
    }

    double primeBuffer(long now) {
        double rate = 0;
        if (ended) {
            boolean explicit = recentSelection(now);
            if (explicit && pending > 0 && now >= observed && now - observed <= EARLY_RATE_MS) rate = pending;
            selectedAt = -1;
            pending = 0;
            buffer(now);
            if (!explicit) preview = tried = true;
        } else buffer(now);
        return rate;
    }

    void buffer(long now) {
        if (ended) {
            epoch++;
            dispatched = -1;
            tried = false;
            playing = ended = false;
            since = now;
        }
        buffering = !playing;
    }

    void play() {
        pending = 0;
        selectedAt = -1;
        ended = buffering = false;
        playing = tried = true;
    }

    // Prime can configure the decoder before its first BUFFERING callback.
    // Revoke both a pending selection and any display work already queued.
    void configured() {
        selectedAt = -1;
        pending = 0;
        dispatched = -1;
        if (!ended) tried = true;
    }

    void stop() {
        // An idle session can announce NONE while a selection is opening.
        // Once metadata arrives, a stop ends that attempt even before BUFFERING.
        if (!ended || pending != 0) selectedAt = -1;
        pending = 0;
        dispatched = -1;
        epoch++;
        ended = true;
        buffering = playing = preview = false;
    }

    void reset() {
        selectedAt = -1;
        stop();
    }

    long offer(long now) {
        if (!buffering || tried || now < since || now - since > MAX_BUFFERING_MS) return 0;
        tried = true;
        dispatched = now;
        return epoch;
    }

    boolean canRequest(long token, long now) {
        return token != 0 && epoch == token && buffering && tried && dispatched >= 0 && now >= dispatched
                && now - dispatched <= MAX_DISPATCH_MS;
    }

    long current() { return ended ? 0 : epoch; }

    boolean open(long token) { return token != 0 && epoch == token && !ended; }

    boolean ended() { return ended; }

    // May keep an already visible menu while Prime autoplays a preview. This flag
    // alone is insufficient: a matching menu rail must still be visible on every scan.
    boolean preview() { return preview; }
}
