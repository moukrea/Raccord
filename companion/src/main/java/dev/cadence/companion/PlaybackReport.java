package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import java.util.function.Supplier;

/**
 * One in-memory reading for the dashboard. The service releases its window independently.
 * A menu or an unresolved surface can follow playback before the viewer returns to Raccord.
 */
final class PlaybackReport {
    private enum Kind { EMPTY, UNRESOLVED, PREVIEW, PLAYBACK, ERROR }

    private Kind kind = Kind.EMPTY;
    private Supplier<String> message = () -> "";
    private boolean exact;

    void reset() {
        kind = Kind.EMPTY;
        exact = false;
        message = () -> "";
    }

    void unresolved(String player, boolean samples) {
        if (kind != Kind.EMPTY && kind != Kind.UNRESOLVED) return;
        kind = Kind.UNRESOLVED;
        message = () -> player + (samples ? tr(" · Frame rate not determined") : tr(" · No usable timestamps"));
    }

    void preview(String player, double fps) {
        if (kind == Kind.PLAYBACK || kind == Kind.ERROR) return;
        kind = Kind.PREVIEW;
        message = () -> player + "  ·  " + RateText.hz(fps) + tr(" fps\nSmall menu preview, refresh rate unchanged");
    }

    void playback(String player, double fps, boolean precise, Supplier<String> decision) {
        if (kind == Kind.ERROR) return;
        kind = Kind.PLAYBACK;
        exact = precise;
        message = () -> tr("Last reading") + "  ·  " + player + "  ·  " + RateText.hz(fps) + tr(" fps  ·  ")
                + (exact ? tr("Requested timestamps") : tr("Estimate")) + "\n" + decision.get();
    }

    void confirmTimestamps() {
        if (kind == Kind.PLAYBACK) exact = true;
    }

    void error(Supplier<String> reason) {
        kind = Kind.ERROR;
        message = reason;
    }

    String text() { return message.get(); }
}
