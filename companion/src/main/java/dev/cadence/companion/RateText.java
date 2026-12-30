package dev.cadence.companion;

import dev.cadence.core.Rates;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

final class RateText {
    private RateText() {}

    static String hz(double value) {
        double rate = Rates.canonical(value);
        return new DecimalFormat("0.###", DecimalFormatSymbols.getInstance(
                dev.cadence.copy.Words.french() ? Locale.FRANCE : Locale.US))
                .format(rate == 0 ? value : rate);
    }
}
