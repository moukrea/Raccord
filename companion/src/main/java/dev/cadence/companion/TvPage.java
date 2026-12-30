package dev.cadence.companion;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.Context;
import dev.cadence.copy.PlayerApp;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

/** Shared 10-foot UI with visual focus, large hit areas and safe TV margins. */
abstract class TvPage extends Activity {
    static final int PAPER = 0xfff0f5ff, MUTED = 0xffb5c5db, AQUA = 0xff66e8ce, WARM = 0xffffce89;
    static final int INK = 0xff0a1422, TILE = 0xff1a2b41;
    final Handler ui = new Handler(Looper.getMainLooper());
    LinearLayout page, left, right;
    TextView status, foot;
    SharedPreferences prefs;
    private static final ExecutorService CHECKS = Executors.newSingleThreadExecutor();
    private int visibleGeneration;

    // Package manager and hardware keystore queries can block for seconds on a busy TV.
    void snapshots(PlayerApp[] apps, Consumer<PlayerState[]> receive) {
        Context context = getApplicationContext();
        int expected = visibleGeneration;
        CHECKS.execute(() -> {
            PlayerState[] states = new PlayerState[apps.length];
            try {
                for (int i = 0; i < apps.length; i++) states[i] = new PlayerState(context, apps[i]);
            } catch (RuntimeException problem) {
                ui.post(() -> {
                    if (expected == visibleGeneration && !isDestroyed() && !isFinishing())
                        toast("Vérification des applications indisponible. Réessaie dans un instant.");
                });
                return;
            }
            ui.post(() -> {
                if (expected == visibleGeneration && !isDestroyed() && !isFinishing()) receive.accept(states);
            });
        });
    }

    @Override public void onPause() {
        visibleGeneration++;
        super.onPause();
    }

    // Keep focus and accessibility announcements stable during periodic status checks.
    static void update(TextView view, String text) {
        if (!TextUtils.equals(view.getText(), text)) view.setText(text);
    }

    static void describe(TextView view, String text) {
        if (!TextUtils.equals(view.getContentDescription(), text)) view.setContentDescription(text);
    }

    int dp(int x) {
        float density = getResources().getDisplayMetrics().density;
        float width = getResources().getDisplayMetrics().widthPixels;
        float height = getResources().getDisplayMetrics().heightPixels;
        return Math.round(x * Math.min(density, Math.min(width / 940f, height / 530f)));
    }

    private LinearLayout box(int orient) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(orient);
        return l;
    }

    TextView text(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        t.setIncludeFontPadding(false);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, dp(size));
        t.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return t;
    }

    TextView line(LinearLayout parent, String s, int size, int height, int color, boolean bold) {
        TextView t = text(s, size, color, bold);
        parent.addView(t, MATCH_PARENT, dp(height));
        return t;
    }

    TextView tag(LinearLayout parent, String name) {
        return line(parent, name, 13, 24, AQUA, true);
    }

    TextView button(LinearLayout parent, String label, int height, View.OnClickListener action) {
        TextView t = text(label, 17, PAPER, true);
        t.setFocusable(true);
        t.setClickable(true);
        t.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(dp(16), 0, dp(16), 0);
        t.setOnClickListener(action);
        t.setOnFocusChangeListener((v, focused) -> paint(t, focused));
        paint(t, false);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH_PARENT, dp(height));
        p.topMargin = dp(8);
        parent.addView(t, p);
        return t;
    }

    void paint(TextView t, boolean focused) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(focused ? AQUA : TILE);
        g.setCornerRadius(dp(9));
        t.setTextColor(focused ? INK : PAPER);
        t.setBackground(g);
    }

    void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    void page(String title, int leftPercent) {
        prefs = getSharedPreferences("cadence", MODE_PRIVATE);
        page = box(LinearLayout.VERTICAL);
        page.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff0e2031, 0xff0b1424, 0xff0a111f}));
        page.setPadding(dp(46), dp(26), dp(46), dp(24));
        LinearLayout head = box(LinearLayout.HORIZONTAL);
        TextView heading = text(title, 24, PAPER, true);
        heading.setCompoundDrawablesWithIntrinsicBounds(getApplicationInfo().icon, 0, 0, 0);
        heading.setCompoundDrawablePadding(dp(4));
        head.addView(heading, new LinearLayout.LayoutParams(0, MATCH_PARENT, 1));
        status = text("", 15, AQUA, true);
        head.addView(status, WRAP_CONTENT, MATCH_PARENT);
        page.addView(head, MATCH_PARENT, dp(46));
        View line = new View(this);
        line.setBackgroundColor(0x443f617f);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH_PARENT, dp(1));
        params.setMargins(0, dp(13), 0, dp(17));
        page.addView(line, params);
        LinearLayout columns = box(LinearLayout.HORIZONTAL);
        left = box(LinearLayout.VERTICAL);
        left.setPadding(0, 0, dp(36), 0);
        right = box(LinearLayout.VERTICAL);
        columns.addView(left, new LinearLayout.LayoutParams(0, MATCH_PARENT, leftPercent));
        columns.addView(right, new LinearLayout.LayoutParams(0, MATCH_PARENT, 100 - leftPercent));
        page.addView(columns, new LinearLayout.LayoutParams(MATCH_PARENT, 0, 1));
        foot = line(page, "", 15, 55, MUTED, false);
        foot.setMaxLines(3);
        setContentView(page);
    }
}
