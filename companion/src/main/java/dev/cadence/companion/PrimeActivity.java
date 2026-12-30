package dev.cadence.companion;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

import dev.cadence.copy.PlayerApp;

/** Do not imply that filtering some offers has enabled the account's purchase restrictions. */
public final class PrimeActivity extends TvPage {
    private static final PlayerApp PRIME = PlayerApp.PRIME;
    private TextView filter, copy, note, official;
    private PlayerState state;

    static Intent intent(Context context) {
        return new Intent(context, PrimeActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        page("Prime Video", 51);
        tag(left, "COPIE PATCHÉE   ·   SANS ADB");
        filter = button(left, "", 46, v -> toggle());
        copy = button(left, "", 46, v -> open());
        note = line(left, "", 16, 86, MUTED, false);
        tag(left, "PROTECTION DES ACHATS");
        button(left, "Configurer le code PIN Amazon", 46,
                v -> startActivity(new Intent(this, PinActivity.class)));
        tag(right, "APPLICATION OFFICIELLE");
        line(right, "Pour voir les titres inclus", 23, 48, PAPER, true);
        line(right, "Dans Prime Video, ouvre l’onglet Prime. Pour les chaînes déjà payées, choisis leur icône dans tes abonnements.",
                17, 100, MUTED, false);
        official = button(right, "", 46, v -> Players.official(this, PRIME.original));
        button(right, "Gérer la copie et ses mises à jour", 46, v -> manage());
        button(right, "Retour", 42, v -> finish());
        update(foot, "Le filtre peut manquer une offre ou masquer un titre inclus. Il ne bloque pas les achats.\n" +
                "Pour éviter une dépense, active les restrictions d’achat sur le compte Amazon.");
        filter.requestFocus();
    }

    private boolean enabled() {
        return prefs.getBoolean(CopySettings.HIDE_EXTRAS, false);
    }

    private void manage() {
        startActivity(CopiesActivity.intent(this, PRIME));
    }

    private void open() {
        if (state == null) { fetch(); return; }
        if (state.configurable()) Players.copy(this, PRIME);
        else manage();
    }

    private void toggle() {
        if (enabled()) {
            prefs.edit().putBoolean(CopySettings.HIDE_EXTRAS, false).apply();
            refresh();
            toast("Filtre désactivé à la prochaine ouverture de la copie.");
            return;
        }
        new AlertDialog.Builder(this).setTitle("Masquer les suppléments dans la copie ?")
                .setMessage("La copie repère le panier jaune dans son menu et recouvre les vignettes reconnues. " +
                        "La touche OK est ignorée si le cadre de sélection est aussi reconnu.\n\n" +
                        "L’analyse reste sur la TV. Aucune image n’est enregistrée ni envoyée par le filtre. " +
                        "Les vidéos et l’application officielle restent intactes.\n\n" +
                        "Certaines offres restent accessibles. Active le code PIN et les restrictions d’achat Amazon.")
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Activer", (dialog, id) -> {
                    prefs.edit().putBoolean(CopySettings.HIDE_EXTRAS, true).apply();
                    refresh();
                    copy.requestFocus();
                }).show();
    }

    private void refresh() {
        PlayerState s = state;
        boolean active = enabled();
        update(filter, "Masquer les suppléments   ·   " + (active ? "Oui" : "Non"));
        if (s == null) {
            update(status, "Vérification…");
            update(copy, "Vérifier la copie");
            update(official, "Ouvrir l’original");
            update(note, "Vérification de la version et de la signature sur cette TV…");
            return;
        }
        update(status, s.status());
        update(copy, s.configurable() ? "Ouvrir la copie" : s.oldPatch() ? "Actualiser le patch"
                : s.available() ? "Créer la copie Prime Video" : "Vérifier la version de Prime Video");
        update(official, s.source != null ? "Ouvrir l’original" : "Installer Prime Video");
        note.setTextColor(active && !s.configurable() ? WARM : MUTED);
        update(note, !active ? "Filtre expérimental des offres avec panier jaune. L’adaptation de la fréquence se règle séparément."
                : s.configurable() ? "Le filtre s’applique à l’ouverture de la copie. Si une offre est masquée, passe au titre suivant avec les flèches."
                : s.oldPatch() ? "Recrée la copie une fois pour utiliser le filtre. Les réglages suivants seront immédiats à la réouverture."
                : s.available() ? "Choix enregistré. Crée et installe la copie pour appliquer le filtre. L’original ne change pas."
                : s.reason());
    }

    private void fetch() {
        snapshots(new PlayerApp[]{PRIME}, values -> {
            state = values[0];
            refresh();
        });
    }

    @Override public void onResume() {
        super.onResume();
        refresh();
        fetch();
    }
}
