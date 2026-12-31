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
    private long selectedAt = -1;
    private long epoch;
    private long since, dispatched;
    private boolean buffering, tried, playing, preview, ended = true;

    void input(boolean select, long now) {
        selectedAt = select && ended ? now : -1;
        if (select) preview = false;
        if (!select && !ended) {
            buffering = false;
            tried = true;
        }
    }

    void primeBuffer(long now) {
        if (ended) {
            boolean explicit = selectedAt >= 0 && now >= selectedAt && now - selectedAt <= SELECT_MS;
            selectedAt = -1;
            buffer(now);
            if (!explicit) preview = tried = true;
        } else buffer(now);
    }

    void buffer(long now) {
        if (ended) {
            epoch++;
            tried = false;
            playing = ended = false;
            since = now;
        }
        buffering = !playing;
    }

    void play() {
        selectedAt = -1;
        ended = buffering = false;
        playing = tried = true;
    }

    void stop() {
        epoch++;
        if (!ended) selectedAt = -1;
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
        return token != 0 && epoch == token && buffering && tried && now >= dispatched
                && now - dispatched <= MAX_DISPATCH_MS;
    }

    long current() { return ended ? 0 : epoch; }

    boolean open(long token) { return token != 0 && epoch == token && !ended; }

    boolean ended() { return ended; }

    // May keep an already visible menu while Prime autoplays a preview. This flag
    // alone is insufficient: a matching menu rail must still be visible on every scan.
    boolean preview() { return preview; }
}
