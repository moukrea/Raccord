package dev.cadence.companion;

import dev.cadence.copy.Words;
import dev.cadence.core.Rates;
import java.util.Map;
import static dev.cadence.copy.Words.tr;

public final class PlaybackReportTests {
    private static void expect(PlaybackReport report, String expected) {
        if (!expected.equals(report.text())) throw new AssertionError(report.text() + " != " + expected);
    }

    public static void main(String[] args) {
        PlaybackReport report = new PlaybackReport();
        expect(report, "");
        report.unresolved("Netflix", false);
        expect(report, "Netflix · No usable timestamps");
        report.unresolved("Netflix", true);
        expect(report, "Netflix · Frame rate not determined");
        report.preview("Prime Video", 30);
        report.unresolved("Prime Video", true);
        expect(report, "Prime Video  ·  30 fps\nSmall menu preview, refresh rate unchanged");

        // A real Prime sequence on the test TV was 25, two small previews, then a stale layer.
        report.playback("Prime Video", 25, false, () -> "No matching mode at this resolution");
        report.preview("Prime Video", 25);
        report.preview("Prime Video", 30);
        report.unresolved("Prime Video", true);
        report.unresolved("Disney+", false);
        expect(report, "Last reading  ·  Prime Video  ·  25 fps  ·  Estimate\nNo matching mode at this resolution");

        report.playback("Disney+", 25, false, () -> "Mode confirmed at 50 Hz");
        report.confirmTimestamps();
        expect(report, "Last reading  ·  Disney+  ·  25 fps  ·  Requested timestamps\nMode confirmed at 50 Hz");

        report.playback("Disney+", 24, true, () -> "Requested 24 Hz");
        expect(report, "Last reading  ·  Disney+  ·  24 fps  ·  Requested timestamps\nRequested 24 Hz");
        report.playback("Disney+", 24, true, () -> "Mode confirmed at 24 Hz");
        report.unresolved("Disney+", true);
        expect(report, "Last reading  ·  Disney+  ·  24 fps  ·  Requested timestamps\nMode confirmed at 24 Hz");
        report.playback("Netflix", Rates.FILM, false, () -> tr("Target ") + RateText.hz(Rates.FILM) + " Hz");
        expect(report, "Last reading  ·  Netflix  ·  23.976 fps  ·  Estimate\nTarget 23.976 Hz");
        Words.use(Map.of("Last reading", "Dernière mesure", "Estimate", "Estimation",
                " fps  ·  ", " i/s  ·  ", "Target ", "Cible "));
        expect(report, "Dernière mesure  ·  Netflix  ·  23,976 i/s  ·  Estimation\nCible 23,976 Hz");
        Words.use(Map.of());
        report.error(() -> "Permission unavailable");
        report.unresolved("Prime Video", false);
        report.preview("Prime Video", 25);
        report.playback("Prime Video", 25, true, () -> "Old request");
        expect(report, "Permission unavailable");
        report.reset();
        expect(report, "");
        report.playback("Prime Video", 25, true, () -> "Target 50 Hz");
        expect(report, "Last reading  ·  Prime Video  ·  25 fps  ·  Requested timestamps\nTarget 50 Hz");
        report.reset();
        expect(report, "");
        System.out.println("PASS · playback summary, previews, language, errors and session reset");
    }
}
