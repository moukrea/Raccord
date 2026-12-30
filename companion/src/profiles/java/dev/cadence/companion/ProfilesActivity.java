package dev.cadence.companion;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import dev.cadence.android.DisplayModes;
import dev.cadence.core.Rates.Mode;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static dev.cadence.companion.RateText.hz;

/** TV controls. Opening the dashboard never enables the service or changes an Android setting. */
public final class ProfilesActivity extends Activity {
    private static final int PAPER = 0xfff0f5ff, MUTED = 0xffb5c5db, AQUA = 0xff66e8ce;
    private static final int INK = 0xff0a1422, TILE = 0xff1a2b41;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Row[] apps = new Row[Targets.IDS.length];
    private Row activate, test, android, trigger;
    private TextView current, details, status, last;
    private ProfilePrefs prefs;
    private int original, testing;
    private long deadline;
    private double testHz;

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout box(int orient) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(orient);
        return l;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        t.setIncludeFontPadding(false);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        t.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return t;
    }

    private final class Row extends LinearLayout {
        final TextView label, value;

        Row(LinearLayout parent, String name, View.OnClickListener action) {
            super(ProfilesActivity.this);
            setOrientation(HORIZONTAL);
            setFocusable(true);
            setClickable(true);
            setPadding(dp(16), 0, dp(16), 0);
            label = text(name, 17, PAPER, true);
            value = text("", 15, AQUA, true);
            addView(label, new LinearLayout.LayoutParams(0, MATCH_PARENT, 1));
            addView(value, WRAP_CONTENT, MATCH_PARENT);
            setOnClickListener(action);
            setOnFocusChangeListener((v, focus) -> paint(focus));
            paint(false);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH_PARENT, dp(47));
            params.topMargin = dp(8);
            parent.addView(this, params);
        }

        private void paint(boolean focus) {
            GradientDrawable shape = new GradientDrawable();
            shape.setCornerRadius(dp(9));
            shape.setColor(focus ? AQUA : TILE);
            label.setTextColor(focus ? INK : PAPER);
            value.setTextColor(focus ? INK : AQUA);
            setBackground(shape);
        }

        void show(String name, String detail) {
            label.setText(name);
            value.setText(detail);
            setContentDescription(detail.isEmpty() ? name : name + ", " + detail);
        }
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new ProfilePrefs(this);
        LinearLayout page = box(LinearLayout.VERTICAL);
        page.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff0e2031, 0xff0b1424, 0xff0a111f}));
        page.setPadding(dp(46), dp(28), dp(46), dp(24));
        LinearLayout head = box(LinearLayout.HORIZONTAL);
        TextView title = text("Cadence TV", 24, PAPER, true);
        title.setCompoundDrawablesWithIntrinsicBounds(getApplicationInfo().icon, 0, 0, 0);
        title.setCompoundDrawablePadding(dp(4));
        head.addView(title, new LinearLayout.LayoutParams(0, MATCH_PARENT, 1));
        status = text("", 15, AQUA, true);
        head.addView(status, WRAP_CONTENT, MATCH_PARENT);
        page.addView(head, MATCH_PARENT, dp(46));
        View line = new View(this);
        line.setBackgroundColor(0x443f617f);
        LinearLayout.LayoutParams lineParams = new LinearLayout.LayoutParams(MATCH_PARENT, dp(1));
        lineParams.setMargins(0, dp(15), 0, dp(20));
        page.addView(line, lineParams);
        LinearLayout columns = box(LinearLayout.HORIZONTAL);
        LinearLayout left = box(LinearLayout.VERTICAL);
        left.setPadding(0, 0, dp(45), 0);
        left.addView(text("FRÉQUENCE ACTUELLE", 13, AQUA, true), MATCH_PARENT, dp(20));
        current = text("", 50, PAPER, true);
        left.addView(current, MATCH_PARENT, dp(63));
        details = text("", 16, MUTED, false);
        details.setMaxLines(3);
        left.addView(details, MATCH_PARENT, dp(64));
        activate = new Row(left, "Activer les profils", v -> activation());
        test = new Row(left, "Tester les modes de l’écran", v -> {
            if (testing != 0) restore(); else modes();
        });
        android = new Row(left, "Réglage Android", v -> displaySettings());
        columns.addView(left, new LinearLayout.LayoutParams(0, MATCH_PARENT, 55));
        LinearLayout right = box(LinearLayout.VERTICAL);
        right.addView(text("CADENCE PAR APPLICATION", 13, AQUA, true), MATCH_PARENT, dp(26));
        for (int i = 0; i < apps.length; i++) {
            final int item = i;
            apps[i] = new Row(right, Targets.NAMES[i], v -> configure(item));
        }
        trigger = new Row(right, "Déclenchement", v -> trigger());
        new Row(right, "Fonctionnement et confidentialité", v -> info());
        columns.addView(right, new LinearLayout.LayoutParams(0, MATCH_PARENT, 45));
        page.addView(columns, new LinearLayout.LayoutParams(MATCH_PARENT, 0, 1));
        last = text("", 15, MUTED, false);
        page.addView(last, MATCH_PARENT, dp(55));
        setContentView(page);
        activate.requestFocus();
    }

    private void activation() {
        restore();
        if (ProfileService.active()) {
            prefs.consent(false);
            ProfileService.stopProfiles();
            refresh();
            return;
        }
        new AlertDialog.Builder(this).setTitle("Autoriser les profils de Cadence TV")
                .setMessage("Avec l’accessibilité, Cadence TV reçoit le nom de l’application à chaque changement de fenêtre "
                        + "pour proposer ou appliquer la fréquence choisie. Le son actif est un indice global. La cadence du film reste inconnue.\n\n"
                        + "Android peut afficher un avertissement sur la saisie. Cadence TV ne lit aucun texte et ne surveille pas tes touches. "
                        + "Aucune donnée envoyée. Seuls tes réglages sont conservés.\n\n"
                        + "Si tu acceptes, active Cadence TV dans Accessibilité. Tu pourras la désactiver ici.")
                .setNegativeButton("Annuler", null)
                .setPositiveButton("J’accepte", (dialog, which) -> {
                    prefs.consent(true);
                    settings(Settings.ACTION_ACCESSIBILITY_SETTINGS, "Accessibilité");
                }).show();
    }

    private void settings(String action, String label) {
        try {
            Intent intent = new Intent(action);
            ResolveInfo route = getPackageManager().resolveActivity(intent,
                    PackageManager.MATCH_DEFAULT_ONLY | PackageManager.MATCH_SYSTEM_ONLY);
            if (route != null && route.priority >= 0 && route.activityInfo != null && route.activityInfo.exported) {
                intent.setClassName(route.activityInfo.packageName, route.activityInfo.name);
                startActivity(intent);
                return;
            }
        } catch (RuntimeException ignored) { /* Fall back to the public top-level screen. */ }
        String path = Settings.ACTION_ACCESSIBILITY_SETTINGS.equals(action)
                ? "Préférences de l’appareil ou Système → Accessibilité → Cadence TV" : label;
        ProfileService.last = "Dans les paramètres de la TV\n" + path;
        Toast.makeText(this, path, Toast.LENGTH_LONG).show();
        try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        catch (RuntimeException ignored) { /* The TV may only expose settings via its remote. */ }
    }

    private void info() {
        new AlertDialog.Builder(this).setTitle("Comment fonctionnent les profils")
                .setMessage("Choisis une cadence pour chaque application ou sélectionne « Demander » pour décider à la télécommande. "
                        + "Ce choix ne mesure pas la cadence du film. Le mode Android laisse le lecteur gérer l’écran.\n\n"
                        + "Android peut ignorer la demande. Elle est retirée quand tu quittes l’application. Une bascule HDMI peut provoquer un bref écran noir.\n\n"
                        + "Le service utilise le nom de l’application et, en mode audio, un indicateur de son actif. "
                        + "Aucune capture, lecture de l’écran, écoute des touches en arrière-plan ou connexion réseau.")
                .setPositiveButton("Fermer", null).show();
    }

    private void trigger() {
        new AlertDialog.Builder(this).setTitle("Quand activer le profil ?")
                .setSingleChoiceItems(new String[]{"Son actif pendant 3 secondes", "À l’ouverture de l’application"},
                    prefs.audio() ? 0 : 1, (dialog, pos) -> {
                        prefs.audio(pos == 0);
                        ProfileService.last = pos == 0
                                ? "Le son actif est un indice global. Un aperçu peut déclencher le profil.\nRetour après 15 secondes sans son ou en quittant l’application."
                                : "Le profil s’applique aussi aux menus. Quitte l’application pour revenir au mode initial.";
                        dialog.dismiss();
                        refresh();
                    }).setNegativeButton("Annuler", null).show();
    }

    private void configure(int app) {
        restore();
        Display display = getWindowManager().getDefaultDisplay();
        Mode mode = DisplayModes.of(display.getMode());
        List<ProfileRules.Choice> choices = ProfileRules.supported(mode, DisplayModes.list(display), false);
        ArrayList<String> labels = new ArrayList<>();
        labels.add("Désactivé · laisser Android gérer");
        labels.add("Demander à la télécommande");
        double saved = prefs.choice(app);
        int checked = saved == ProfileRules.ASK ? 1 : saved == 0 ? 0 : -1;
        for (ProfileRules.Choice choice : choices) {
            if (saved == choice.fps) checked = labels.size();
            labels.add(choice.description());
        }
        new AlertDialog.Builder(this).setTitle(Targets.NAMES[app] + "  ·  Profil de lecture")
                .setSingleChoiceItems(labels.toArray(new String[0]), checked, (dialog, pos) -> {
                    double fps = pos == 0 ? 0 : pos == 1 ? ProfileRules.ASK : choices.get(pos - 2).fps;
                    prefs.choice(app, fps);
                    String help = fps == ProfileRules.ASK ? "Le sélecteur se ferme après 12 s sans action."
                            : fps == 0 ? "Android et le lecteur gardent la main." : "Cadence fixe, à adapter selon le programme.";
                    ProfileService.last = Targets.NAMES[app] + "  ·  " + ProfileRules.label(fps) + "     " + help
                            + (fps != 0 && !ProfileService.active() ? "\nActive les profils pour utiliser ce choix." : "");
                    dialog.dismiss();
                    refresh();
                }).setNegativeButton("Annuler", null).show();
    }

    private String preference() {
        if (Build.VERSION.SDK_INT < 31) return "Écran";
        try {
            int pref = getSystemService(DisplayManager.class).getMatchContentFrameRateUserPreference();
            if (pref == DisplayManager.MATCH_CONTENT_FRAMERATE_ALWAYS) return "Toujours";
            if (pref == DisplayManager.MATCH_CONTENT_FRAMERATE_NEVER) return "Jamais";
            if (pref == DisplayManager.MATCH_CONTENT_FRAMERATE_SEAMLESSS_ONLY) return "Sans coupure";
        } catch (RuntimeException | LinkageError ignored) { /* Vendor implementation may vary. */ }
        return "Non précisé";
    }

    private void displaySettings() {
        restore();
        String header = Build.VERSION.SDK_INT >= 31 ? "Préférence indiquée par Android  ·  " + preference()
                : "Cette version d’Android ne publie pas la préférence d’adaptation.";
        new AlertDialog.Builder(this).setTitle("Adaptation native")
                .setMessage(header + "\n\nSi l’option existe, ouvre Écran et son puis l’adaptation à la fréquence du contenu. "
                        + "Autoriser les changements avec coupure peut provoquer un bref écran noir.\n\n"
                        + "Le lecteur doit demander cette adaptation. S’il le fait déjà, désactive son profil Cadence TV.")
                .setPositiveButton("Ouvrir les réglages", (d, w) -> settings(Settings.ACTION_DISPLAY_SETTINGS, "Écran et son"))
                .setNegativeButton("Fermer", null).show();
    }

    private void modes() {
        Display d = getWindowManager().getDefaultDisplay();
        Mode now = DisplayModes.of(d.getMode());
        ArrayList<Mode> matches = new ArrayList<>();
        ArrayList<String> labels = new ArrayList<>();
        for (Mode m : DisplayModes.list(d)) {
            if (m.width != now.width || m.height != now.height || m.id == now.id) continue;
            matches.add(m);
            labels.add(hz(m.hz) + " Hz");
        }
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle("Tester 10 secondes · coupure possible");
        if (matches.isEmpty()) b.setMessage("Android ne propose aucune autre fréquence à cette résolution.");
        else b.setItems(labels.toArray(new String[0]), (dialog, pos) -> {
            WindowManager.LayoutParams p = getWindow().getAttributes();
            original = p.preferredDisplayModeId;
            testHz = matches.get(pos).hz;
            p.preferredDisplayModeId = testing = matches.get(pos).id;
            deadline = SystemClock.uptimeMillis() + 10000;
            getWindow().setAttributes(p);
            refresh();
        });
        b.setNegativeButton("Fermer", null).show();
    }

    private void restore() {
        if (testing == 0) return;
        Mode actual = DisplayModes.of(getWindowManager().getDefaultDisplay().getMode());
        boolean obtained = actual.id == testing || Math.abs(actual.hz - testHz) <= testHz * .00036;
        String outcome = obtained ? "Mode confirmé par Android" :
                SystemClock.uptimeMillis() < deadline ? "Test interrompu" : "Mode non obtenu";
        ProfileService.last = outcome + "  ·  Demande de " + hz(testHz) + " Hz\n"
                + "Fréquence avant le retour au mode initial  ·  " + hz(actual.hz) + " Hz";
        WindowManager.LayoutParams p = getWindow().getAttributes();
        if (p.preferredDisplayModeId == testing) {
            p.preferredDisplayModeId = original;
            getWindow().setAttributes(p);
        }
        testing = 0;
    }

    private void refresh() {
        Display d = getWindowManager().getDefaultDisplay();
        Mode now = DisplayModes.of(d.getMode());
        TreeSet<Double> rates = new TreeSet<>();
        for (Mode m : DisplayModes.list(d)) {
            if (m.width == now.width && m.height == now.height) rates.add(m.hz);
        }
        ArrayList<String> labels = new ArrayList<>();
        for (double rate : rates) labels.add(hz(rate));
        current.setText(hz(now.hz) + " Hz");
        String list = labels.size() > 1 ? String.join("  ·  ", labels) + " Hz" : "Une seule fréquence disponible";
        details.setText(now.width + " × " + now.height + " px\n" + list);
        boolean enabled = ProfileService.active();
        status.setText(enabled ? "●   Profils actifs" : "Profils désactivés");
        activate.show(enabled ? "Désactiver les profils" : "Activer les profils", "");
        android.show("Réglage Android", preference());
        trigger.show("Déclenchement", prefs.audio() ? "Son actif" : "À l’ouverture");
        for (int i = 0; i < apps.length; i++) {
            apps[i].show(Targets.NAMES[i], ProfileRules.label(prefs.choice(i)));
        }
        long seconds = (deadline - SystemClock.uptimeMillis() + 999) / 1000;
        if (testing != 0 && seconds <= 0) restore();
        test.show(testing == 0 ? "Tester les modes de l’écran" : "Revenir au mode initial", testing == 0 ? "" : seconds + " s");
        if (testing != 0) {
            last.setText("Test de " + hz(testHz) + " Hz  ·  Android signale " + hz(now.hz)
                    + " Hz\nLa préférence initiale sera rétablie automatiquement.");
        } else if (!ProfileService.last.isEmpty()) {
            last.setText(ProfileService.last);
        } else if (rates.size() < 2) {
            last.setText("Android ne propose aucune autre fréquence à cette résolution.\nUn profil ne peut pas ajouter un mode absent de la liste de l’écran.");
        } else {
            last.setText("Choisis une cadence fixe ou « Demander » pour décider à la télécommande.\nLes profils ne mesurent pas la cadence du film.");
        }
    }

    private final Runnable ticker = new Runnable() {
        @Override public void run() { refresh(); ui.postDelayed(this, 750); }
    };

    @Override public void onResume() {
        super.onResume();
        ProfileService.dashboard();
        ticker.run();
    }

    @Override public void onPause() {
        ui.removeCallbacks(ticker);
        restore();
        super.onPause();
    }
}
