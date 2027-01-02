package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.drawable.Drawable;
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
    int PAPER, MUTED, ACCENT, WARM, INK, TILE, SURFACE, SOFT, FOCUS;
    private static Typeface regular, semibold;
    private String appearance;
    boolean dark;
    LinearLayout head;
    TextView titleView;
    final Handler ui = new Handler(Looper.getMainLooper());
    LinearLayout page, left, right;
    TextView status, foot;
    SharedPreferences prefs;
    private static final ExecutorService CHECKS = Executors.newSingleThreadExecutor();
    private int visibleGeneration;

    private String appearance() {
        return prefs.getString("theme", "system") + "/" + prefs.getString("language", "system")
                + "/" + (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK);
    }

    private void palette() {
        appearance = appearance();
        String theme = prefs.getString("theme", "system");
        int night = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        dark = "dark".equals(theme) || ("system".equals(theme) && night != Configuration.UI_MODE_NIGHT_NO);
        PAPER = dark ? 0xfff2f2f0 : 0xff141414;
        MUTED = dark ? 0xffafafa9 : 0xff5d5d59;
        ACCENT = dark ? 0xff63e4cb : 0xff006b5c;
        WARM = dark ? 0xfff0aa45 : 0xff935900;
        INK = dark ? 0xff101a2d : 0xffffffff;
        TILE = dark ? 0xff202023 : 0xffffffff;
        SOFT = dark ? 0xff302f33 : 0xffeeedeb;
        SURFACE = dark ? 0xff0f0f10 : 0xfff1f1ef;
        FOCUS = dark ? 0xff63e4cb : 0xff007666;
        if (regular == null) {
            regular = Typeface.createFromAsset(getAssets(), "fonts/plex-400.ttf");
            semibold = Typeface.createFromAsset(getAssets(), "fonts/plex-600.ttf");
        }
    }

    @Override public void onResume() {
        super.onResume();
        if (prefs != null && !appearance().equals(appearance)) recreate();
    }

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
                        toast(tr("Could not check the apps. Please try again shortly."));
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
        t.setTypeface(bold ? semibold : regular);
        return t;
    }

    TextView line(LinearLayout parent, String s, int size, int height, int color, boolean bold) {
        TextView t = text(s, size, color, bold);
        parent.addView(t, MATCH_PARENT, dp(height));
        return t;
    }

    TextView tag(LinearLayout parent, String name) {
        return line(parent, name, 16, 25, MUTED, true);
    }

    TextView button(LinearLayout parent, String label, int height, View.OnClickListener action) {
        TextView t = text(label, 16, PAPER, true);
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

    TextView link(LinearLayout parent, String label, int height, View.OnClickListener action) {
        TextView item = button(parent,label,height,action);
        HomeRow.attach(this,item,HomeRow.ARROW);
        return item;
    }

    final class Toggle {
        final TextView label;
        private final HomeRow mark;
        private boolean checked;

        Toggle(LinearLayout parent, String name, int height, View.OnClickListener action) {
            label = button(parent,name,height,action);
            mark = HomeRow.attach(TvPage.this,label,HomeRow.SWITCH);
            label.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View v,
                        android.view.accessibility.AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(v,info);
                    info.setClassName("android.widget.Switch");
                    info.setCheckable(true);
                    info.setChecked(checked);
                }
            });
        }

        void set(boolean enabled) {
            checked = enabled;
            mark.active(enabled);
        }
    }

    void paint(TextView t, boolean focused) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(focused ? FOCUS : TILE);
        g.setCornerRadius(dp(13));
        t.setTextColor(focused ? INK : PAPER);
        t.setBackground(g);
        t.setElevation(dp(focused ? 4 : dark ? 0 : 1));
    }

    void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    Drawable mark(int size) {
        Drawable logo = getDrawable(getApplicationInfo().icon);
        logo.setBounds(0,0,dp(size),dp(size));
        return logo;
    }

    void page(String title, int leftPercent) {
        prefs = getSharedPreferences("cadence", MODE_PRIVATE);
        palette();
        page = box(LinearLayout.VERTICAL);
        page.setBackgroundColor(SURFACE);
        page.setPadding(dp(44), dp(23), dp(44), dp(20));
        head = box(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        titleView = text(title, 23, PAPER, true);
        titleView.setCompoundDrawables(mark(36), null, null, null);
        titleView.setCompoundDrawablePadding(dp(12));
        titleView.setSingleLine(true);
        head.addView(titleView, new LinearLayout.LayoutParams(0, MATCH_PARENT, 1));
        status = text("", 15, MUTED, true);
        status.setMaxWidth(dp(403));
        status.setMaxLines(2);
        head.addView(status, WRAP_CONTENT, MATCH_PARENT);
        LinearLayout.LayoutParams bar = new LinearLayout.LayoutParams(MATCH_PARENT, dp(46));
        bar.bottomMargin = dp(25);
        page.addView(head, bar);
        LinearLayout columns = box(LinearLayout.HORIZONTAL);
        left = box(LinearLayout.VERTICAL);
        left.setPadding(0, 0, dp(30), 0);
        right = box(LinearLayout.VERTICAL);
        columns.addView(left, new LinearLayout.LayoutParams(0, MATCH_PARENT, leftPercent));
        columns.addView(right, new LinearLayout.LayoutParams(0, MATCH_PARENT, 100 - leftPercent));
        page.addView(columns, new LinearLayout.LayoutParams(MATCH_PARENT, 0, 1));
        foot = line(page, "", 14, 55, MUTED, false);
        foot.setMaxLines(3);
        setContentView(page);
    }
}
