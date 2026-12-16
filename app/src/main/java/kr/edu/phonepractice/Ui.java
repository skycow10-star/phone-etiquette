package kr.edu.phonepractice;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 코드로 화면을 만들 때 쓰는 작은 도우미. */
public final class Ui {
    private Ui() { }

    public static final int BLUE = Color.rgb(30, 110, 220);
    public static final int NAVY = Color.rgb(20, 60, 120);
    public static final int GREEN = Color.rgb(31, 168, 85);
    public static final int DGREEN = Color.rgb(26, 127, 69);
    public static final int RED = Color.rgb(229, 72, 77);
    public static final int DRED = Color.rgb(200, 38, 44);
    public static final int AMBER = Color.rgb(245, 181, 61);
    public static final int DAMBER = Color.rgb(180, 83, 9);
    public static final int INK = Color.rgb(26, 29, 36);
    public static final int GRAY = Color.rgb(75, 85, 99);
    public static final int MUTED = Color.rgb(107, 114, 128);
    public static final int LINE = Color.rgb(229, 231, 235);
    public static final int BG = Color.rgb(246, 247, 250);
    public static final int DARK = Color.rgb(20, 23, 28);
    public static final int DARK2 = Color.rgb(44, 50, 62);
    public static final int HINT_BG = Color.rgb(255, 246, 224);
    public static final int HINT_FG = Color.rgb(110, 65, 0);

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    public static GradientDrawable rounded(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    public static GradientDrawable rounded(int color, float radiusPx, int strokePx, int strokeColor) {
        GradientDrawable g = rounded(color, radiusPx);
        g.setStroke(strokePx, strokeColor);
        return g;
    }

    public static GradientDrawable oval(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    public static Button button(Context c, String s, int bg, int fg) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(fg);
        b.setTextSize(15);
        b.setBackground(rounded(bg, dp(c, 12)));
        b.setPadding(dp(c, 6), dp(c, 2), dp(c, 6), dp(c, 2));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setStateListAnimator(null);
        return b;
    }

    public static Button outline(Context c, String s) {
        Button b = button(c, s, Color.WHITE, INK);
        b.setBackground(rounded(Color.WHITE, dp(c, 12), dp(c, 1), Color.rgb(213, 217, 224)));
        return b;
    }

    public static ImageView icon(Context c, int res, int color) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setColorFilter(color, PorterDuff.Mode.SRC_IN);
        return v;
    }

    /** 동그란 아이콘 버튼 + 아래 글자. */
    public static LinearLayout roundButton(Context c, int iconRes, String label, int bg, int fg, int labelColor, int sizeDp) {
        LinearLayout box = col(c);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout circle = new FrameLayout(c);
        circle.setBackground(oval(bg));
        ImageView ic = icon(c, iconRes, fg);
        int is = dp(c, sizeDp * 0.42f);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(is, is, Gravity.CENTER);
        circle.addView(ic, ilp);
        box.addView(circle, new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        if (label != null) {
            TextView t = text(c, label, 13, labelColor, false);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(c, 6), 0, 0);
            box.addView(t);
        }
        box.setClickable(true);
        box.setContentDescription(label);
        return box;
    }

    public static LinearLayout.LayoutParams weight(Context c, int heightDp, int marginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, heightDp > 0 ? dp(c, heightDp) : LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        int m = dp(c, marginDp);
        lp.setMargins(m, m, m, m);
        return lp;
    }

    public static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    public static LinearLayout.LayoutParams matchWrap(Context c, int topDp) {
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = dp(c, topDp);
        return lp;
    }

    public static LinearLayout.LayoutParams fixed(Context c, int wDp, int hDp) {
        return new LinearLayout.LayoutParams(wDp > 0 ? dp(c, wDp) : LinearLayout.LayoutParams.MATCH_PARENT, dp(c, hDp));
    }

    public static EditText edit(Context c, String hint, boolean number) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setInputType(number ? InputType.TYPE_CLASS_NUMBER : InputType.TYPE_CLASS_TEXT);
        return e;
    }

    public static TextView label(Context c, String s) {
        TextView t = text(c, s, 13, GRAY, true);
        t.setPadding(0, dp(c, 10), 0, 0);
        return t;
    }

    public static View gap(Context c, int dpH) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, dpH)));
        return v;
    }

    public static View spacer(Context c) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, 0, 1f));
        return v;
    }

    /** 흰 카드. */
    public static LinearLayout card(Context c) {
        LinearLayout l = col(c);
        l.setBackground(rounded(Color.WHITE, dp(c, 14), dp(c, 1), Color.rgb(230, 232, 236)));
        int p = dp(c, 14);
        l.setPadding(p, p, p, p);
        return l;
    }

    /** 노란 힌트 상자. */
    public static TextView hint(Context c, String s) {
        TextView t = text(c, s, 13, HINT_FG, false);
        t.setBackground(rounded(HINT_BG, dp(c, 12)));
        t.setPadding(dp(c, 12), dp(c, 9), dp(c, 12), dp(c, 9));
        t.setLineSpacing(0, 1.2f);
        return t;
    }

    public static TextView chip(Context c, String s, int bg, int fg) {
        TextView t = text(c, s, 12, fg, true);
        t.setBackground(rounded(bg, dp(c, 14)));
        t.setPadding(dp(c, 10), dp(c, 4), dp(c, 10), dp(c, 4));
        return t;
    }

    public static void center(TextView t) { t.setGravity(Gravity.CENTER); }

    /** 줄바꿈되는 칩 목록 (간단한 흐름 배치). */
    public static LinearLayout flow(Context c, java.util.List<View> items, int maxPerRow) {
        LinearLayout box = col(c);
        LinearLayout r = null;
        for (int i = 0; i < items.size(); i++) {
            if (i % maxPerRow == 0) {
                r = row(c);
                box.addView(r, matchWrap(c, i == 0 ? 0 : 6));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(c, 6);
            r.addView(items.get(i), lp);
        }
        return box;
    }
}
