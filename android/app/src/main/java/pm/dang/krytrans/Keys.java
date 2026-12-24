package pm.dang.krytrans;

import android.annotation.SuppressLint;
import android.graphics.Typeface;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Mặt phím. Mỗi phím là một view liền kề nhau nên không có khe chết, gõ nhiều ngón được. */
@SuppressLint("ViewConstructor")
final class Keys extends LinearLayout {
    interface Host { void type(String s); void delete(); void enter(); void globe(); }
    private static final String[] ABC = {"1234567890", "qwertyuiop", "asdfghjkl", "zxcvbnm"}, NUM = {"1234567890", "@#$%&-+()/", "=_[]{}<>|~", "*\"':;!?"}, EMO = {"😊😂🤣❤️😍🙏👍👌", "👏💪🎉🔥✅😅😭🤔", "😘😋😴🤝👋💯😡😱", "😎🥰😢🙌☀️"};
    private final Ui u; private final Host host; private int page; private boolean up, caps; private long upAt; String enter = "⏎";
    Keys(Ui u, Host h) { super(u.c); this.u = u; host = h; setOrientation(VERTICAL); setPadding(u.dp(3), u.dp(2), u.dp(3), 0); show(0); }

    void show(int p) {
        page = p; removeAllViews(); String[] rows = p == 0 ? ABC : p == 1 ? NUM : EMO;
        for (int r = 0; r < 4; r++) {
            LinearLayout l = line(); if (p == 0 && r == 2) l.addView(new View(u.c), w(.5f));
            if (r == 3) l.addView(p == 0 ? key("⇧", caps ? "Khoá chữ hoa" : "Chữ hoa", !up && !caps, 0, this::shift) : key(p == 1 ? "☺" : "?123", p == 1 ? "Biểu tượng" : "Số và ký hiệu", true, 0, () -> show(p == 1 ? 2 : 1)), w(1.5f));
            java.text.BreakIterator b = java.text.BreakIterator.getCharacterInstance(); b.setText(rows[r]);
            for (int a = b.first(), z = b.next(); z != java.text.BreakIterator.DONE; a = z, z = b.next()) { String s = rows[r].substring(a, z), v = p == 0 && (up || caps) ? s.toUpperCase() : s; l.addView(key(v, v, false, 1, () -> { host.type(v); if (up && page == 0) { up = false; show(0); } }), w(1)); }
            if (r == 3) l.addView(key("⌫", "Xoá", true, 2, host::delete), w(1.5f)); if (p == 0 && r == 2) l.addView(new View(u.c), w(.5f));
        }
        LinearLayout l = line(); l.addView(key(p == 0 ? "?123" : "abc", p == 0 ? "Số và ký hiệu" : "Chữ cái", true, 0, () -> show(p == 0 ? 1 : 0)), w(1.5f));
        l.addView(key("⌨", "Đổi bàn phím khác", true, 0, host::globe), w(1)); l.addView(key(",", "Dấu phẩy", false, 1, () -> host.type(",")), w(1)); l.addView(key("dấu cách", "Dấu cách", false, 1, () -> host.type(" ")), w(4));
        l.addView(key(".", "Dấu chấm", false, 1, () -> host.type(".")), w(1)); l.addView(key(enter, "Xuống dòng hoặc gửi", true, 0, host::enter), w(1.5f));
    }
    void enter(String s) { if (!enter.equals(s)) { enter = s; show(page); } }
    private void shift() { long n = System.currentTimeMillis(); if (caps) { caps = up = false; } else if (up && n - upAt < 400) { caps = true; } else up = !up; upAt = n; show(0); }

    private LinearLayout line() { LinearLayout l = new LinearLayout(u.c); addView(l, new LayoutParams(Ui.FILL, height())); return l; }
    int height() { return u.dp(u.c.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE ? 38 : 48); }
    private static LayoutParams w(float x) { return new LayoutParams(0, Ui.FILL, x); }
    /** act: 0 bấm khi nhả tay, 1 gõ ngay khi chạm, 2 giữ để lặp lại. */
    @SuppressLint("ClickableViewAccessibility")
    private TextView key(String s, String say, boolean alt, int act, Runnable r) {
        TextView t = new TextView(u.c); t.setText(s); t.setContentDescription(say); t.setGravity(Gravity.CENTER); t.setSingleLine(); t.setTextColor(u.text); t.setIncludeFontPadding(false);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, s.length() > 2 && !s.startsWith("❤") && !s.startsWith("☀") ? 14 : page == 2 ? 24 : 21); if (alt) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        int ic = switch (s) { case "⇧" -> caps ? R.drawable.k_caps : R.drawable.k_shift; case "⌫" -> R.drawable.k_del; case "⏎" -> R.drawable.k_enter; case "⌨" -> R.drawable.k_globe; case "☺" -> R.drawable.k_emo; default -> 0; };
        StateListDrawable g = new StateListDrawable(); int[] m = {u.dp(3), u.dp(4)}; int off = alt ? u.soft : u.card;
        g.addState(new int[]{android.R.attr.state_pressed}, new InsetDrawable(u.box(u.dark ? 0xFF4A5E78 : 0xFFC9D3DD, 8), m[0], m[1], m[0], m[1])); g.addState(new int[0], new InsetDrawable(u.box(off, 8), m[0], m[1], m[0], m[1])); 
        android.graphics.drawable.Drawable x = ic == 0 ? null : u.c.getDrawable(ic);
        if (x == null) t.setBackground(g);
        else {
            // Đặt ở lớp nền: chữ một dòng căn giữa bị cuộn ngang, hình ở lớp phủ sẽ rơi ra ngoài.
            t.setText(""); x.setTint(s.equals("⇧") && !up && !caps ? u.dim : u.text);
            android.graphics.drawable.LayerDrawable y = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{g, x});
            y.setLayerGravity(1, Gravity.CENTER); y.setLayerSize(1, u.dp(22), u.dp(22)); t.setBackground(y);
        }
        t.setOnClickListener(v -> r.run());
        Runnable again = new Runnable() { public void run() { r.run(); t.postDelayed(this, 45); } };
        t.setOnTouchListener((v, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) { v.setPressed(true); v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); if (act > 0) r.run(); if (act == 2) t.postDelayed(again, 380); }
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) { v.setPressed(false); t.removeCallbacks(again); if (act == 0 && a == MotionEvent.ACTION_UP) v.post(r); }
            return true;
        });
        return t;
    }
}
