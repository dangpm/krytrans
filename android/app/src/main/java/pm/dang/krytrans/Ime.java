package pm.dang.krytrans;

import android.content.ClipboardManager;
import android.inputmethodservice.InputMethodService;
import android.text.InputType;
import android.text.method.ScrollingMovementMethod;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;
import java.util.Set;
import org.json.JSONObject;

/** Bàn phím đầy đủ: gõ Telex, đọc tin vừa copy, đổi câu trong ô sang tiếng Anh, câu mẫu, lịch sử copy, tất cả ở một chỗ. */
public final class Ime extends InputMethodService implements Keys.Host {
    private static final Set<String> CHAT = Set.of("com.tencent.mm", "com.zing.zalo", "com.facebook.orca", "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "com.google.android.apps.messaging", "com.android.mms", "jp.naver.line.android", "com.instagram.android", "com.viber.voip", "com.slack", "com.skype.raider", "com.microsoft.teams");
    private Ui u; private Keys keys; private TextView line, sub, lang, read, write, undo, hide; private LinearLayout card, strip, list; private ScrollView panel; private Api.Job job, side; private String[] last;
    private String src = "", en = "", raw = "", done = ""; private boolean secret, vi = true; private long space;
    private final ClipboardManager.OnPrimaryClipChangedListener heard = () -> { keep(); if (isInputViewShown()) offer(); };

    @Override public void onCreate() { super.onCreate(); getSystemService(ClipboardManager.class).addPrimaryClipChangedListener(heard); }
    @Override public void onDestroy() { getSystemService(ClipboardManager.class).removePrimaryClipChangedListener(heard); BubbleService.typing(false); stop(); super.onDestroy(); }
    @Override public void onWindowShown() { super.onWindowShown(); BubbleService.typing(true); }
    @Override public void onWindowHidden() { super.onWindowHidden(); BubbleService.typing(false); }
    @Override public boolean onEvaluateFullscreenMode() { return false; }

    @Override public View onCreateInputView() {
        u = new Ui(this); LinearLayout l = u.col(0); l.setBackgroundColor(u.bg);
        card = u.col(4); card.setPadding(u.dp(16), u.dp(10), u.dp(16), u.dp(2)); line = u.label("", 17, u.text); line.setMaxLines(5); line.setMovementMethod(new ScrollingMovementMethod()); sub = u.label("", 14, u.dim); sub.setMaxLines(3);
        line.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE); card.addView(line, Ui.wide()); card.addView(sub, Ui.wide()); l.addView(card, Ui.wide());
        LinearLayout r = u.row(6); r.setPadding(u.dp(6), u.dp(6), u.dp(6), u.dp(2));
        lang = tool("VI", () -> { flush(); vi = !vi; lang.setText(vi ? "VI" : "EN"); lang.setContentDescription(vi ? "Đang gõ tiếng Việt" : "Đang gõ tiếng Anh"); }); lang.setContentDescription("Đang gõ tiếng Việt"); read = tool("Đọc tin", this::readClip); write = tool("Dịch sang Anh", this::translate); undo = tool("Hoàn tác", this::undo); hide = tool("Ẩn", this::clear);
        r.addView(lang); r.addView(read, Ui.grow()); r.addView(undo, Ui.grow()); r.addView(write, new LinearLayout.LayoutParams(0, Ui.WRAP, 1.5f)); r.addView(hide); l.addView(r, Ui.wide());
        strip = u.row(6); strip.setPadding(u.dp(6), u.dp(4), u.dp(6), 0); l.addView(strip, Ui.wide());
        keys = new Keys(u, this); l.addView(keys, Ui.wide());
        list = u.col(6); list.setPadding(u.dp(8), u.dp(8), u.dp(8), u.dp(8)); panel = new ScrollView(this); panel.addView(list); l.addView(panel, new LinearLayout.LayoutParams(Ui.FILL, keys.height() * 5 + u.dp(2)));
        // Chừa thanh điều hướng ngay từ đầu. Đợi hệ thống báo thì cửa sổ đã đo xong, hàng phím cuối bị cắt.
        try { l.setPadding(0, 0, 0, foot(getSystemService(android.view.WindowManager.class).getCurrentWindowMetrics().getWindowInsets())); } catch (RuntimeException ignored) { }
        l.setOnApplyWindowInsetsListener((v, i) -> { int b = foot(i); if (b != v.getPaddingBottom()) { v.setPadding(0, 0, 0, b); v.post(v::requestLayout); } return i; });
        clear(); return l;
    }
    private int foot(WindowInsets i) { return u.dp(4) + i.getInsets(WindowInsets.Type.navigationBars() | WindowInsets.Type.tappableElement()).bottom; }
    private TextView tool(String s, Runnable r) { TextView t = u.button(s, false, r); t.setTextSize(14); t.setMinHeight(u.dp(42)); t.setPadding(u.dp(12), 0, u.dp(12), 0); return t; }

    @Override public void onStartInputView(EditorInfo e, boolean restarting) {
        super.onStartInputView(e, restarting); raw = ""; last = null;
        int cls = e.inputType & InputType.TYPE_MASK_CLASS, v = e.inputType & InputType.TYPE_MASK_VARIATION;
        secret = cls == InputType.TYPE_CLASS_TEXT && (v == InputType.TYPE_TEXT_VARIATION_PASSWORD || v == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD || v == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD) || cls != InputType.TYPE_CLASS_TEXT;
        keys.enter(action() ? switch (e.imeOptions & EditorInfo.IME_MASK_ACTION) { case EditorInfo.IME_ACTION_SEND -> "Gửi"; case EditorInfo.IME_ACTION_SEARCH -> "Tìm"; case EditorInfo.IME_ACTION_GO -> "Đi"; case EditorInfo.IME_ACTION_NEXT -> "Tiếp"; default -> "Xong"; } : "⏎");
        if (!restarting) { keys.show(cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE || cls == InputType.TYPE_CLASS_DATETIME ? 1 : 0); clear(); }
        if (!secret) { keep(); offer(); }
    }
    @Override public void onFinishInputView(boolean f) { flush(); super.onFinishInputView(f); stop(); }
    private void stop() { if (job != null) job.cancel(); if (side != null) side.cancel(); }

    // ---- gõ ----
    private boolean telex() { return vi && !secret; }
    @Override public void type(String s) {
        InputConnection ic = getCurrentInputConnection(); if (ic == null) return;
        if (telex() && s.length() == 1 && Character.isLetter(s.charAt(0))) { last = null; raw += s; ic.setComposingText(Telex.convert(raw), 1); return; }
        last = null; if (!Character.isDigit(s.charAt(0))) expand(ic, s); flush(); long now = System.currentTimeMillis();
        if (s.equals(" ") && !secret && last == null && now - space < 350) { CharSequence b = ic.getTextBeforeCursor(2, 0); if (b != null && b.length() == 2 && b.charAt(1) == ' ' && Character.isLetterOrDigit(b.charAt(0))) { ic.beginBatchEdit(); ic.deleteSurroundingText(1, 0); ic.commitText(". ", 1); ic.endBatchEdit(); space = 0; return; } }
        space = s.equals(" ") ? now : 0; ic.commitText(s, 1);
    }
    /** Gõ tắt: hết một từ mà trùng danh sách thì thay bằng chữ đầy đủ. Dính sau số (50k) thì để yên. Xoá ngay sau đó là lấy lại chữ tắt. */
    private void expand(InputConnection ic, String s) {
        if (raw.isEmpty() || !telex()) return; String w = Telex.convert(raw), v = Mem.get(this).full(w, raw); if (v == null) return;
        CharSequence b = ic.getTextBeforeCursor(w.length() + 1, 0); if (b != null && b.length() > w.length() && Character.isLetterOrDigit(b.charAt(0))) return;
        ic.commitText(v, 1); raw = ""; last = new String[]{w, v + s};
    }
    @Override public void delete() {
        InputConnection ic = getCurrentInputConnection(); if (ic == null) return;
        if (last != null) { String[] x = last; last = null; CharSequence b = ic.getTextBeforeCursor(x[1].length(), 0); if (b != null && x[1].contentEquals(b)) { ic.beginBatchEdit(); ic.deleteSurroundingText(x[1].length(), 0); ic.commitText(x[0], 1); ic.endBatchEdit(); return; } }
        if (!raw.isEmpty()) {
            String now = Telex.convert(raw), left = now.substring(0, now.length() - 1); raw = Telex.keys(left);
            if (Telex.convert(raw).equals(left)) ic.setComposingText(left, 1); else { raw = ""; ic.setComposingText(left, 1); ic.finishComposingText(); }
            return;
        }
        CharSequence sel = ic.getSelectedText(0); if (sel != null && sel.length() > 0) ic.commitText("", 1); else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
    }
    private boolean action() { EditorInfo e = getCurrentInputEditorInfo(); int a = e.imeOptions & EditorInfo.IME_MASK_ACTION; return (e.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0 && a != EditorInfo.IME_ACTION_NONE && a != EditorInfo.IME_ACTION_UNSPECIFIED; }
    @Override public void enter() {
        flush(); InputConnection ic = getCurrentInputConnection(); if (ic == null) return; EditorInfo e = getCurrentInputEditorInfo();
        if (action()) ic.performEditorAction(e.imeOptions & EditorInfo.IME_MASK_ACTION); else if ((e.inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0) ic.commitText("\n", 1); else sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
    }
    @Override public void globe() { flush(); if (!switchToPreviousInputMethod()) getSystemService(InputMethodManager.class).showInputMethodPicker(); }
    private void flush() { raw = ""; InputConnection ic = getCurrentInputConnection(); if (ic != null) ic.finishComposingText(); }
    @Override public void onUpdateSelection(int os, int oe, int ns, int ne, int cs, int ce) { super.onUpdateSelection(os, oe, ns, ne, cs, ce); if (!raw.isEmpty() && (ns != ce || ne != ce) && ce >= 0) flush();
        // Ô vừa trống sau khi đã dịch là tin đã gửi: dọn khung để đọc được tin kế tiếp.
        if (!en.isEmpty() && ns == 0 && ne == 0 && field().isEmpty()) clear();
    }

    // ---- đọc tin vừa copy ----
    private void offer() {
        if (secret || !en.isEmpty()) return; String t = Pane.fresh(this, 90_000); boolean fresh = !t.isEmpty() && !t.equals(done); u.look(read, fresh); u.look(write, !fresh);
        EditorInfo e = getCurrentInputEditorInfo(); if (fresh && Mem.get(this).autoRead && Api.hasKey(this) && e != null && CHAT.contains(e.packageName)) read(t, true);
    }
    private void readClip() { String t = Pane.clip(this, getSystemService(ClipboardManager.class)); if (t.isEmpty()) say("Copy một tin nhắn trước, rồi bấm Đọc tin.", "", false); else read(t.length() > 4000 ? t.substring(0, 4000) : t, false); }
    private void read(String t, boolean auto) {
        stop(); done = t; en = ""; chips(); Ui.show(undo, false); Ui.show(read, true); u.look(read, false); u.look(write, true);
        job = Api.go(j -> {
            boolean v = Tr.vietnamese(getApplicationContext(), t); if (v && auto) return ""; j.ui(() -> say("Đang đọc tin…", "", false));
            return Tr.translate(getApplicationContext(), j, t, v, null, null, s -> line.setText(s));
        }, new Api.Done<>() { public void ok(String r) { if (!r.isEmpty()) say(r, "Tin vừa copy: " + t.replace('\n', ' '), false); } public void fail(String m) { done = ""; say(m, "", true); } });
    }
    private void say(String a, String b, boolean bad) { line.setText(a); line.scrollTo(0, 0); line.setTextColor(bad ? u.bad : u.text); sub.setText(b); sub.setSingleLine(b.startsWith("Tin vừa")); sub.setEllipsize(android.text.TextUtils.TruncateAt.END); if (!b.startsWith("Tin vừa")) sub.setMaxLines(3); Ui.show(sub, !b.isEmpty()); Ui.show(card, true); Ui.show(hide, true); }
    private void clear() { stop(); src = en = ""; keysBack(); chips(); Ui.show(strip, !secret); Ui.show(card, false); Ui.show(hide, false); Ui.show(undo, false); Ui.show(read, !secret); Ui.show(write, !secret); u.look(read, false); u.look(write, true); busy(false); }
    private void busy(boolean on) { write.setEnabled(!on); write.setAlpha(on ? 0.5f : 1); }

    // ---- hàng công cụ và các bảng ----
    private TextView chip(String s, boolean on, Runnable r) { TextView t = u.button(s, on, r); t.setTextSize(14); t.setMinHeight(u.dp(38)); t.setPadding(u.dp(4), 0, u.dp(4), 0); return t; }
    private void chips() {
        String tone = Mem.get(this).tone; strip.removeAllViews();
        strip.addView(chip("Câu mẫu", false, this::snips), Ui.grow()); strip.addView(chip("Đã copy", false, this::clips), Ui.grow());
        strip.addView(chip(tone.isEmpty() ? "Giọng" : tone, false, this::tones), Ui.grow()); strip.addView(chip("Học từ", false, this::words), Ui.grow());
    }
    /** Chọn giọng: nhớ cho các câu sau, và nếu câu vừa dịch còn trong ô thì đổi luôn. */
    private void tones() {
        strip.removeAllViews(); Mem m = Mem.get(this);
        for (String[] t : Tr.TONES) { String v = t[1].isEmpty() ? "" : t[0]; strip.addView(chip(t[0], m.tone.equals(v), () -> { boolean same = m.tone.equals(v); m.tone = v; m.save(); if (en.isEmpty()) chips(); else { tones(); if (!same) run(src, en); } }), Ui.grow()); }
    }
    private void keysBack() { Ui.show(panel, false); Ui.show(keys, true); }
    private void open(String title, String none, TextView... more) {
        flush(); list.removeAllViews(); LinearLayout r = u.row(6); r.addView(u.bold(title, 16), Ui.grow()); for (TextView t : more) if (t != null) r.addView(t); r.addView(small("Bàn phím", this::keysBack)); list.addView(r, Ui.wide());
        if (none != null) list.addView(u.label(none, 15, u.dim)); panel.scrollTo(0, 0); Ui.show(keys, false); Ui.show(panel, true);
    }
    private TextView small(String s, Runnable r) { TextView t = chip(s, false, r); t.setPadding(u.dp(12), 0, u.dp(12), 0); return t; }
    private void item(String a, String b, Runnable tap, TextView... more) {
        LinearLayout r = u.row(6), x = u.col(2); r.setBackground(u.box(u.card, 10)); r.setPadding(u.dp(12), u.dp(6), u.dp(6), u.dp(6)); r.setMinimumHeight(u.dp(48));
        TextView p = u.label(a, 16, u.text); p.setMaxLines(2); p.setEllipsize(android.text.TextUtils.TruncateAt.END); x.addView(p); if (!b.isEmpty()) { TextView q = u.label(b, 14, u.dim); q.setMaxLines(2); q.setEllipsize(android.text.TextUtils.TruncateAt.END); x.addView(q); }
        x.setOnClickListener(v -> tap.run()); r.addView(x, Ui.grow()); for (TextView t : more) r.addView(t); list.addView(r, Ui.wide());
    }
    private void put(String s) { flush(); InputConnection ic = getCurrentInputConnection(); if (ic != null) ic.commitText(s, 1); keysBack(); }

    private void snips() {
        Mem m = Mem.get(this); List<JSONObject> l = Mem.list(m.snips); flush(); String now = field().trim();
        TextView add = now.isEmpty() ? null : small("Lưu câu trong ô", () -> { if (!en.isEmpty() && now.equals(en.trim())) m.addSnip(src.trim(), en); else m.addSnip(now, ""); snips(); });
        open("Câu mẫu", l.isEmpty() ? "Gõ một câu hay dùng vào ô chat, rồi mở lại đây để lưu." : null, add);
        for (int i = l.size() - 1; i >= 0; i--) { JSONObject o = l.get(i); String v = o.optString("vi"), e = o.optString("en"); item(v, e, () -> put(v), small("Tiếng Anh", () -> { if (e.isEmpty()) snipEn(v); else put(e); }), small("Xoá", () -> { m.dropSnip(v); snips(); })); }
    }
    private void snipEn(String v) {
        stop(); say("Đang dịch câu mẫu…", "", false);
        job = Api.go(j -> Tr.translate(getApplicationContext(), j, v, true, null, null, null), new Api.Done<>() { public void ok(String r) { Mem.get(Ime.this).addSnip(v, r); snips(); say("Đã dịch và lưu câu mẫu. Bấm Tiếng Anh để đưa vào ô.", "", false); } public void fail(String m) { say(m, "", true); } });
    }

    /** Ghi lại chữ vừa copy, trừ thứ app nguồn đánh dấu nhạy cảm và thứ trông như mã hay mật khẩu. */
    private void keep() {
        ClipboardManager c = getSystemService(ClipboardManager.class); android.content.ClipDescription d = c.getPrimaryClipDescription(); if (d == null || !(d.hasMimeType("text/plain") || d.hasMimeType("text/html"))) return;
        if (d.getExtras() != null && d.getExtras().getBoolean("android.content.extra.IS_SENSITIVE")) return; Mem.get(this).addClip(Pane.clip(this, c), d.getTimestamp());
    }
    private void clips() {
        Mem m = Mem.get(this); List<JSONObject> l = Mem.list(m.clips);
        open("Đã copy", !m.keepClips ? "Lịch sử copy đang tắt. Bật lại trong Cài đặt của KryTrans." : l.isEmpty() ? "Chưa có gì. Chữ bạn copy sẽ hiện ở đây, 20 đoạn gần nhất." : null, l.isEmpty() ? null : small("Xoá hết", () -> { m.clearClips(false); clips(); }));
        for (int pin = 1; pin >= 0; pin--) for (int i = l.size() - 1; i >= 0; i--) { JSONObject o = l.get(i); boolean on = o.optBoolean("pin"); if (on != (pin == 1)) continue; String t = o.optString("text"); item(t, "", () -> put(t), small(on ? "Bỏ ghim" : "Ghim", () -> { m.pinClip(o); clips(); }), small("Xoá", () -> { m.dropClip(t); clips(); })); }
    }

    /** Các từ trong câu tiếng Anh đang xem. Chạm một từ để xem nghĩa trong câu đó và lưu vào sổ từ. */
    private void words() {
        String t = !en.isEmpty() ? en : done; if (t.isEmpty() || en.isEmpty() && Tr.marked(t)) { open("Học từ", "Copy một tin tiếng Anh hoặc dịch một câu trước, rồi mở lại đây."); return; }
        open("Chạm từ muốn học", null); LinearLayout res = u.col(6); list.addView(res, Ui.wide()); java.util.Set<String> seen = new java.util.HashSet<>(); LinearLayout row = null; int left = 0, full = getResources().getDisplayMetrics().widthPixels - u.dp(16);
        for (String w : t.split("[^\\p{L}'’-]+")) {
            if (w.length() < 2 || !seen.add(w.toLowerCase()) || seen.size() > 80) continue; TextView b = small(w, () -> look(w, t, res)); b.measure(0, 0); int need = b.getMeasuredWidth() + u.dp(6);
            if (row == null || need > left) { row = u.row(6); list.addView(row, Ui.wide()); left = full; } row.addView(b); left -= need;
        }
    }
    private void look(String w, String t, LinearLayout res) {
        if (side != null) side.cancel(); res.removeAllViews(); res.addView(u.label("Đang tra “" + w + "”…", 15, u.dim)); panel.scrollTo(0, 0);
        side = Api.go(j -> Tr.phrases(getApplicationContext(), j, t, w), new Api.Done<>() {
            public void ok(List<JSONObject> p) { res.removeAllViews(); if (p.isEmpty()) { res.addView(u.label("Không tra được từ này.", 15, u.dim)); return; } View v = Pane.phrase(u, Mem.get(Ime.this), p.get(0)); v.setBackground(u.box(u.card, 10)); v.setPadding(u.dp(12), u.dp(8), u.dp(8), u.dp(8)); res.addView(v, Ui.wide()); }
            public void fail(String m) { res.removeAllViews(); res.addView(u.label(m, 15, u.bad)); }
        });
    }

    // ---- đổi câu trong ô ----
    private String field() {
        InputConnection ic = getCurrentInputConnection(); if (ic == null || secret) return "";
        ExtractedText t = ic.getExtractedText(new ExtractedTextRequest(), 0); if (t != null && t.text != null && t.startOffset == 0) return t.text.toString();
        CharSequence a = ic.getTextBeforeCursor(8000, 0), s = ic.getSelectedText(0), b = ic.getTextAfterCursor(8000, 0); return (a == null ? "" : a.toString()) + (s == null ? "" : s) + (b == null ? "" : b);
    }
    /** Chỉ thay khi chữ trong ô vẫn đúng là câu đã dịch, và đọc lại để chắc đã vào. */
    private boolean replace(String old, String now) {
        flush(); InputConnection ic = getCurrentInputConnection(); if (ic == null || !field().equals(old)) return false;
        ic.beginBatchEdit(); if (!ic.setSelection(0, old.length())) ic.performContextMenuAction(android.R.id.selectAll);
        ic.commitText(now, 1); ic.endBatchEdit(); return field().equals(now);
    }
    private void translate() {
        flush(); String t = field(); if (t.isBlank()) { say("Gõ câu tiếng Việt trước, rồi bấm Dịch sang Anh.", "", false); return; }
        en = ""; run(t, t);
    }
    /** Dịch source rồi thay cho chữ old đang nằm trong ô. Đổi giọng thì old là câu tiếng Anh cũ. */
    private void run(String source, String old) {
        stop(); src = source; keysBack(); say(en.isEmpty() ? "Đang dịch…" : "Đang đổi giọng…", "", false); busy(true); Ui.show(undo, false); Ui.show(read, true); String tone = Mem.get(this).tone;
        job = Api.go(j -> Tr.translate(getApplicationContext(), j, source.trim(), true, null, null, tone, s -> line.setText(s)), new Api.Done<>() {
            public void ok(String r) {
                busy(false);
                if (!replace(old, r)) { en = ""; chips(); Ui.copy(Ime.this, r); say(r, "Chữ trong ô đã đổi hoặc app không cho thay. Câu tiếng Anh đã được chép, bạn dán vào nhé.", false); return; }
                en = r; tones(); Ui.show(undo, true); Ui.show(read, false); say("Đang dịch ngược để bạn kiểm…", "", false);
                side = Api.go(j -> Tr.back(getApplicationContext(), j, r), new Api.Done<>() { public void ok(String v) { say("Người nhận sẽ hiểu: " + v, "", false); } public void fail(String m) { say("Đã đổi sang tiếng Anh, nhưng chưa dịch ngược được.", m, false); } });
            }
            public void fail(String m) { busy(false); if (!en.isEmpty()) { Ui.show(undo, true); Ui.show(read, false); } say(m, "", true); }
        });
    }
    private void undo() { if (replace(en, src)) clear(); else say("Chữ trong ô đã đổi nên không hoàn tác được.", "", true); }
}
