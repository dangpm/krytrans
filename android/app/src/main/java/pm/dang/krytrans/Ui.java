package pm.dang.krytrans;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Màu và khối dựng chung. Theo bộ nhận diện ~dang.pm: navy, ngà, xanh sương. */
final class Ui {
    static final int FILL = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    final Context c; final boolean dark; final int bg, card, soft, text, dim, main, onMain, bad;
    private final float d;
    Ui(Context c) {
        this.c = c; d = c.getResources().getDisplayMetrics().density;
        dark = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        bg = dark ? 0xFF101923 : 0xFFF4F2ED; card = dark ? 0xFF1A2633 : 0xFFFFFFFF; soft = dark ? 0xFF26354A : 0xFFE9E7E0;
        text = dark ? 0xFFEDEAE3 : 0xFF20252B; dim = dark ? 0xFFA9B3BE : 0xFF5A616A; main = dark ? 0xFFDCE5EE : 0xFF172B45; onMain = dark ? 0xFF172B45 : 0xFFFFFFFF; bad = dark ? 0xFFF0A79F : 0xFFA3342B;
    }
    int dp(float x) { return Math.round(x * d); }
    Drawable box(int color, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(r)); return g; }
    private Drawable press(int color, float r) { return new RippleDrawable(ColorStateList.valueOf(dark ? 0x33FFFFFF : 0x22172B45), box(color, r), box(0xFFFFFFFF, r)); }

    TextView label(String s, float size, int color) { TextView t = new TextView(c); t.setText(s); t.setTextSize(size); t.setTextColor(color); t.setLineSpacing(0, 1.15f); return t; }
    TextView bold(String s, float size) { TextView t = label(s, size, text); t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); return t; }
    TextView button(String s, boolean primary, Runnable r) {
        TextView t = label(s, 15, primary ? onMain : text); t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); t.setGravity(Gravity.CENTER); t.setSingleLine();
        t.setMinHeight(dp(48)); t.setPadding(dp(16), 0, dp(16), 0); t.setBackground(press(primary ? main : soft, 12)); t.setOnClickListener(v -> r.run());
        t.setAccessibilityDelegate(new View.AccessibilityDelegate() { @Override public void onInitializeAccessibilityNodeInfo(View h, android.view.accessibility.AccessibilityNodeInfo i) { super.onInitializeAccessibilityNodeInfo(h, i); i.setClassName("android.widget.Button"); } });
        return t;
    }
    void look(TextView b, boolean primary) { b.setTextColor(primary ? onMain : text); b.setBackground(press(primary ? main : soft, 12)); }
    EditText field(String hint, boolean many) {
        EditText e = new EditText(c); e.setHint(hint); e.setTextSize(17); e.setTextColor(text); e.setHintTextColor(dim); e.setBackground(box(soft, 12)); e.setPadding(dp(14), dp(12), dp(14), dp(12)); e.setMinHeight(dp(48));
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | (many ? InputType.TYPE_TEXT_FLAG_MULTI_LINE : 0)); if (many) e.setMaxLines(6);
        return e;
    }
    LinearLayout col(int gap) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); if (gap > 0) { gap(l, gap); } return l; }
    LinearLayout row(int gap) { LinearLayout l = new LinearLayout(c); l.setGravity(Gravity.CENTER_VERTICAL); gap(l, gap); return l; }
    private void gap(LinearLayout l, int g) { GradientDrawable s = new GradientDrawable(); s.setSize(dp(g), dp(g)); l.setDividerDrawable(s); l.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE); }
    LinearLayout cardBox(int gap) { LinearLayout l = col(gap); l.setBackground(box(card, 18)); l.setPadding(dp(18), dp(18), dp(18), dp(18)); return l; }
    static LinearLayout.LayoutParams grow() { return new LinearLayout.LayoutParams(0, WRAP, 1); }
    static LinearLayout.LayoutParams wide() { return new LinearLayout.LayoutParams(FILL, WRAP); }
    static void show(View v, boolean on) { v.setVisibility(on ? View.VISIBLE : View.GONE); }
    static void copy(Context c, String s) { c.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("KryTrans", s)); }
}
