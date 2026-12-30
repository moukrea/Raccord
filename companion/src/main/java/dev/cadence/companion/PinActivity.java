package dev.cadence.companion;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.ImageView;

/** Link to Amazon only. Neither the PIN nor the account is requested or read here. */
public final class PinActivity extends TvPage {
    private static final String LINK = "https://www.primevideo.com/settings/parental-controls";

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        page("Protéger les achats", 60);
        update(status, "Compte Prime Video");
        tag(left, "DANS LES PARAMÈTRES AMAZON");
        line(left, "1    Ouvre la page du contrôle parental avec le compte titulaire, sur la TV ou via le QR code.",
                17, 76, PAPER, false);
        line(left, "2    Crée un code PIN de compte et garde-le secret. Créer le code seul ne suffit pas.",
                17, 70, PAPER, false);
        line(left, "3    Active les restrictions d’achat. Vérifie que le code est demandé avant tout achat ou nouvel abonnement.",
                17, 78, PAPER, false);
        button(left, "Ouvrir la page Prime Video", 44, v -> browse()).requestFocus();
        button(left, "Retour", 44, v -> finish());
        tag(right, "AVEC TON TÉLÉPHONE");
        ImageView code = new ImageView(this);
        code.setContentDescription("Contrôle parental sur primevideo.com");
        code.setImageResource(getResources().getIdentifier("prime_pin", "drawable", getPackageName()));
        code.setScaleType(ImageView.ScaleType.FIT_START);
        right.addView(code, dp(232), dp(232));
        line(right, "www.primevideo.com\n/settings/parental-controls", 16, 63, MUTED, false);
        update(foot, "Raccord ne connaît ni ton code ni l’état des restrictions. Saisis le code uniquement chez Amazon.\n" +
                "Sur Fire TV, configure aussi le contrôle parental dans les paramètres de l’appareil.");
    }

    private void browse() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(LINK))
                    .addCategory(Intent.CATEGORY_BROWSABLE));
        } catch (RuntimeException unavailable) {
            toast("Aucun navigateur disponible sur cette TV. Utilise le QR code avec ton téléphone.");
        }
    }
}
