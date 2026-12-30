package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.ImageView;

/** Link to Amazon only. Neither the PIN nor the account is requested or read here. */
public final class PinActivity extends TvPage {
    private static final String LINK = "https://www.primevideo.com/settings/parental-controls";

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        page(tr("Protect purchases"), 60);
        update(status, tr("Prime Video account"));
        tag(left, tr("Amazon settings"));
        line(left, tr("1    Open parental controls with the account owner’s login on your TV or scan the QR code."),
                17, 76, PAPER, false);
        line(left, tr("2    Set a private account PIN. You still need to turn on purchase restrictions."),
                17, 70, PAPER, false);
        line(left, tr("3    Turn on purchase restrictions. Check that Amazon asks for the PIN before purchases and new subscriptions."),
                17, 78, PAPER, false);
        button(left, tr("Open Prime Video settings"), 44, v -> browse()).requestFocus();
        button(left, tr("Back"), 44, v -> finish());
        tag(right, tr("On your phone"));
        ImageView code = new ImageView(this);
        code.setContentDescription(tr("Parental controls on primevideo.com"));
        code.setImageResource(getResources().getIdentifier("prime_pin", "drawable", getPackageName()));
        code.setScaleType(ImageView.ScaleType.FIT_START);
        right.addView(code, dp(232), dp(232));
        line(right, "www.primevideo.com\n/settings/parental-controls", 16, 63, MUTED, false);
        update(foot, tr("Enter your PIN on Amazon only. Raccord cannot see your PIN or whether restrictions are enabled.\n") +
                tr("On Fire TV, set up parental controls in device settings too."));
    }

    private void browse() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(LINK))
                    .addCategory(Intent.CATEGORY_BROWSABLE));
        } catch (RuntimeException unavailable) {
            toast(tr("No browser available on this TV. Use your phone to scan the QR code."));
        }
    }
}
