package dev.cadence.companion;

import android.app.Dialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

/** Shared TV modal. Keep actions reachable while long notices and patch lists scroll. */
final class TvDialog {
    private final TvPage page;
    private String title = "", message = "";
    private String[] choices;
    private boolean[] checked;
    private int selected = -1, focusAt;
    private EditText input;
    private final String[] captions = new String[3];
    private final DialogInterface.OnClickListener[] actions = new DialogInterface.OnClickListener[3];
    private DialogInterface.OnClickListener choose;
    private DialogInterface.OnDismissListener onDismiss;

    TvDialog(TvPage page) { this.page = page; }

    TvDialog setTitle(String text) { title = text; return this; }
    TvDialog setMessage(String text) { message = text; return this; }
    TvDialog setView(EditText field) { input = field; return this; }
    TvDialog setOnDismissListener(DialogInterface.OnDismissListener listener) {
        onDismiss = listener;
        return this;
    }

    TvDialog setItems(String[] labels, DialogInterface.OnClickListener listener) {
        choices = labels;
        choose = listener;
        return this;
    }

    TvDialog checkedItems(boolean[] marked) { checked = marked; return this; }

    TvDialog focusedItem(int index) { focusAt = index; return this; }

    TvDialog setSingleChoiceItems(String[] labels, int active, DialogInterface.OnClickListener listener) {
        selected = focusAt = active;
        return setItems(labels, listener);
    }

    TvDialog setNegativeButton(String text, DialogInterface.OnClickListener action) {
        captions[0] = text;
        actions[0] = action;
        return this;
    }

    TvDialog setNeutralButton(String text, DialogInterface.OnClickListener action) {
        captions[1] = text;
        actions[1] = action;
        return this;
    }

    TvDialog setPositiveButton(String text, DialogInterface.OnClickListener action) {
        captions[2] = text;
        actions[2] = action;
        return this;
    }

    private int dp(int size) { return page.dp(size); }

    private GradientDrawable surface(int fill, int edge, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(dp(radius));
        if (edge != 0) bg.setStroke(Math.max(1,dp(1)),edge);
        return bg;
    }

    private void paint(TextView view, boolean focused, boolean primary) {
        int base = primary ? (page.dark ? 0xff173932 : 0xffd5f3ed) : page.SOFT;
        view.setTextColor(focused ? page.INK : primary ? page.ACCENT : page.PAPER);
        view.setBackground(surface(focused ? page.FOCUS : base,0,11));
    }

    private static void invoke(Dialog dialog, DialogInterface.OnClickListener action, int which) {
        if (!dialog.isShowing()) return;
        // A dismiss listener may discard an unapproved download. Start the selected
        // operation before delivering that callback, including on a slow TV.
        if (action != null) action.onClick(dialog,which);
        dialog.dismiss();
    }

    void show() {
        if (page.isFinishing() || page.isDestroyed()) return;
        Dialog dialog = new Dialog(page,android.R.style.Theme_Material_Dialog_NoActionBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window window = dialog.getWindow();
        if (window == null) return;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.CENTER);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(page.dark ? .69f : .45f);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setTitle(title);
        if (onDismiss != null) dialog.setOnDismissListener(d -> {
            if (!page.isDestroyed() && !page.isFinishing()) onDismiss.onDismiss(d);
        });

        LinearLayout content = new LinearLayout(page);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setBackground(surface(page.TILE,page.dark ? 0xff37373a : 0xffdedfdb,21));
        content.setPadding(dp(26),dp(21),dp(26),dp(23));
        TextView heading = page.text(title,22,page.PAPER,true);
        heading.setMaxLines(2);
        heading.setEllipsize(TextUtils.TruncateAt.END);
        heading.setCompoundDrawables(page.mark(29),null,null,null);
        heading.setCompoundDrawablePadding(dp(11));
        heading.setMinHeight(dp(35));
        content.addView(heading,MATCH_PARENT,WRAP_CONTENT);

        boolean three = captions[1] != null && captions[2] != null;
        final int limit = dp(three ? 257 : 290);
        ScrollView scroll = new ScrollView(page) {
            @Override protected void onMeasure(int width, int height) {
                int available = MeasureSpec.getMode(height) == MeasureSpec.UNSPECIFIED
                        ? limit : Math.min(limit,MeasureSpec.getSize(height));
                super.onMeasure(width,MeasureSpec.makeMeasureSpec(available,MeasureSpec.AT_MOST));
            }
        };
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setScrollbarFadingEnabled(false);
        scroll.setClipToPadding(true);
        scroll.setPadding(dp(3),0,dp(13),0);
        LinearLayout body = new LinearLayout(page);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body,MATCH_PARENT,WRAP_CONTENT);
        LinearLayout.LayoutParams center = new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT);
        center.topMargin = dp(15);
        content.addView(scroll,center);
        if (!message.isEmpty()) {
            TextView detail = page.text(message,16,page.PAPER,false);
            detail.setLineSpacing(dp(1),1);
            detail.setPadding(dp(2),0,dp(3),dp(3));
            body.addView(detail,MATCH_PARENT,WRAP_CONTENT);
        }

        View initial = null;
        if (choices != null) {
            for (int i = 0; i < choices.length; i++) {
                final int index = i;
                TextView choice = page.button(body,choices[i],43,v -> invoke(dialog,choose,index));
                choice.setSingleLine(false);
                choice.setMaxLines(3);
                choice.setMinHeight(dp(43));
                choice.setPadding(dp(15),dp(9),dp(15),dp(9));
                LinearLayout.LayoutParams slot = (LinearLayout.LayoutParams) choice.getLayoutParams();
                slot.height = WRAP_CONTENT;
                if (i == 0) slot.topMargin = 0;
                boolean chosen = checked == null ? i == selected : i < checked.length && checked[i];
                if (selected >= 0 || checked != null) {
                    choice.setSelected(chosen);
                    HomeRow.attach(page,choice,HomeRow.CHECK).active(chosen);
                }
                choice.setOnFocusChangeListener((v,focused) -> paint(choice,focused,chosen));
                paint(choice,false,chosen);
                if (i == Math.max(0, Math.min(choices.length-1,focusAt))) initial = choice;
            }
        }
        if (input != null) {
            input.setTypeface(heading.getTypeface());
            input.setTextColor(page.PAPER);
            input.setHintTextColor(page.MUTED);
            input.setTextSize(TypedValue.COMPLEX_UNIT_PX,dp(17));
            input.setPadding(dp(14),0,dp(14),0);
            input.setBackground(surface(page.SOFT,0,10));
            input.setOnFocusChangeListener((v,focused) ->
                    v.setBackground(surface(page.SOFT,focused ? page.ACCENT : 0,10)));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH_PARENT,dp(48));
            params.topMargin = dp(14);
            body.addView(input,params);
            initial = input;
        }

        LinearLayout buttons = new LinearLayout(page);
        buttons.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams footer = new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT);
        footer.topMargin = dp(19);
        content.addView(buttons,footer);
        int[] kinds = {DialogInterface.BUTTON_NEGATIVE, DialogInterface.BUTTON_NEUTRAL, DialogInterface.BUTTON_POSITIVE};
        for (int i = 0; i < captions.length; i++) {
            if (captions[i] == null) continue;
            final int index = i;
            TextView action = page.text(captions[i],16,page.PAPER,true);
            action.setFocusable(true);
            action.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View v,
                        android.view.accessibility.AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(v,info);
                    info.setClassName("android.widget.Button");
                }
            });
            action.setGravity(Gravity.CENTER);
            action.setMinWidth(dp(112));
            action.setMinHeight(dp(44));
            action.setPadding(dp(16),dp(8),dp(16),dp(8));
            action.setMaxLines(2);
            action.setOnClickListener(v -> invoke(dialog,actions[index],kinds[index]));
            action.setOnFocusChangeListener((v,focused) -> paint(action,focused,index == 2));
            paint(action,false,i == 2);
            LinearLayout.LayoutParams slot = new LinearLayout.LayoutParams(WRAP_CONTENT,WRAP_CONTENT);
            if (i != 0) slot.leftMargin = dp(10);
            buttons.addView(action,slot);
            if (initial == null) initial = action;
        }
        // Keep long text readable using only the D-pad. Short messages skip
        // the scroll container when moving between buttons.
        scroll.setFocusable(false);
        scroll.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob) -> {
            boolean overflow = body.getMeasuredHeight() > b - t;
            scroll.setFocusable(overflow && choices == null && input == null);
            if (overflow && choices == null && input == null)
                scroll.setBackground(surface(Color.TRANSPARENT,scroll.hasFocus() ? page.ACCENT : 0,7));
        });
        scroll.setOnFocusChangeListener((v,focused) ->
                scroll.setBackground(surface(Color.TRANSPARENT,focused ? page.ACCENT : 0,7)));
        dialog.setContentView(content);
        dialog.show();
        if (initial != null) initial.requestFocusFromTouch();
        window.setLayout(dp(three ? 719 : choices != null && message.isEmpty() ? 514 : 626),WRAP_CONTENT);
    }
}
