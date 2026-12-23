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
import android.widget.TextView;
import java.util.Set;

/** Bàn phím đầy đủ: gõ Telex, đọc tin vừa copy, đổi câu trong ô sang tiếng Anh, tất cả ở một chỗ. */
public final class Ime extends InputMethodService implements Keys.Host {
    private static final Set<String> CHAT = Set.of("com.tencent.mm", "com.zing.zalo", "com.facebook.orca", "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "com.google.android.apps.messaging", "com.android.mms", "jp.naver.line.android", "com.instagram.android", "com.viber.voip", "com.slack", "com.skype.raider", "com.microsoft.teams");
    private Ui u; private Keys keys; private TextView line, sub, lang, read, write, undo, hide; private LinearLayout card; private Api.Job job, side;
    private String src = "", en = "", raw = "", done = ""; private boolean secret, vi = true; private long space;
    private final ClipboardManager.OnPrimaryClipChangedListener heard = () -> { if (isInputViewShown()) offer(); };

    @Override public void onCreate() { super.onCreate(); getSystemService(ClipboardManager.class).addPrimaryClipChangedListener(heard); }
    @Override public void onDestroy() { getSystemService(ClipboardManager.class).removePrimaryClipChangedListener(heard); stop(); super.onDestroy(); }
    @Override public boolean onEvaluateFullscreenMode() { return false; }

    @Override public View onCreateInputView() {
        u = new Ui(this); LinearLayout l = u.col(0); l.setBackgroundColor(u.bg);
        card = u.col(4); card.setPadding(u.dp(16), u.dp(10), u.dp(16), u.dp(2)); line = u.label("", 17, u.text); line.setMaxLines(5); line.setMovementMethod(new ScrollingMovementMethod()); sub = u.label("", 14, u.dim); sub.setMaxLines(3);
        line.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE); card.addView(line, Ui.wide()); card.addView(sub, Ui.wide()); l.addView(card, Ui.wide());
        LinearLayout r = u.row(6); r.setPadding(u.dp(6), u.dp(6), u.dp(6), u.dp(2));
        lang = tool("VI", () -> { flush(); vi = !vi; lang.setText(vi ? "VI" : "EN"); lang.setContentDescription(vi ? "Đang gõ tiếng Việt" : "Đang gõ tiếng Anh"); }); lang.setContentDescription("Đang gõ tiếng Việt"); read = tool("Đọc tin", this::readClip); write = tool("Dịch sang Anh", this::translate); undo = tool("Hoàn tác", this::undo); hide = tool("Ẩn", this::clear);
        r.addView(lang); r.addView(read, Ui.grow()); r.addView(undo, Ui.grow()); r.addView(write, new LinearLayout.LayoutParams(0, Ui.WRAP, 1.5f)); r.addView(hide); l.addView(r, Ui.wide());
        keys = new Keys(u, this); l.addView(keys, Ui.wide());
        l.setOnApplyWindowInsetsListener((v, i) -> { v.setPadding(0, 0, 0, u.dp(4) + i.getInsets(WindowInsets.Type.navigationBars() | WindowInsets.Type.tappableElement()).bottom); return i; });
        clear(); return l;
    }
    private TextView tool(String s, Runnable r) { TextView t = u.button(s, false, r); t.setTextSize(14); t.setMinHeight(u.dp(42)); t.setPadding(u.dp(12), 0, u.dp(12), 0); return t; }

    @Override public void onStartInputView(EditorInfo e, boolean restarting) {
        super.onStartInputView(e, restarting); raw = "";
        int cls = e.inputType & InputType.TYPE_MASK_CLASS, v = e.inputType & InputType.TYPE_MASK_VARIATION;
        secret = cls == InputType.TYPE_CLASS_TEXT && (v == InputType.TYPE_TEXT_VARIATION_PASSWORD || v == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD || v == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD) || cls != InputType.TYPE_CLASS_TEXT;
        keys.enter(action() ? switch (e.imeOptions & EditorInfo.IME_MASK_ACTION) { case EditorInfo.IME_ACTION_SEND -> "Gửi"; case EditorInfo.IME_ACTION_SEARCH -> "Tìm"; case EditorInfo.IME_ACTION_GO -> "Đi"; case EditorInfo.IME_ACTION_NEXT -> "Tiếp"; default -> "Xong"; } : "⏎");
        if (!restarting) { keys.show(cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE || cls == InputType.TYPE_CLASS_DATETIME ? 1 : 0); clear(); }
        cap(); if (!secret) offer();
    }
    @Override public void onFinishInputView(boolean f) { flush(); super.onFinishInputView(f); stop(); }
    private void stop() { if (job != null) job.cancel(); if (side != null) side.cancel(); }

    // ---- gõ ----
    private boolean telex() { return vi && !secret; }
    @Override public void type(String s) {
        InputConnection ic = getCurrentInputConnection(); if (ic == null) return;
        if (telex() && s.length() == 1 && Character.isLetter(s.charAt(0))) { raw += s; ic.setComposingText(Telex.convert(raw), 1); return; }
        flush(); long now = System.currentTimeMillis();
        if (s.equals(" ") && !secret && now - space < 350) { CharSequence b = ic.getTextBeforeCursor(2, 0); if (b != null && b.length() == 2 && b.charAt(1) == ' ' && Character.isLetterOrDigit(b.charAt(0))) { ic.beginBatchEdit(); ic.deleteSurroundingText(1, 0); ic.commitText(". ", 1); ic.endBatchEdit(); space = 0; cap(); return; } }
        space = s.equals(" ") ? now : 0; ic.commitText(s, 1); if (!Character.isLetter(s.charAt(0))) cap();
    }
    @Override public void delete() {
        InputConnection ic = getCurrentInputConnection(); if (ic == null) return;
        if (!raw.isEmpty()) {
            String now = Telex.convert(raw), left = now.substring(0, now.length() - 1); raw = Telex.keys(left);
            if (Telex.convert(raw).equals(left)) ic.setComposingText(left, 1); else { raw = ""; ic.setComposingText(left, 1); ic.finishComposingText(); }
            if (left.isEmpty()) cap(); return;
        }
        CharSequence sel = ic.getSelectedText(0); if (sel != null && sel.length() > 0) ic.commitText("", 1); else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
        cap();
    }
    private boolean action() { EditorInfo e = getCurrentInputEditorInfo(); int a = e.imeOptions & EditorInfo.IME_MASK_ACTION; return (e.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0 && a != EditorInfo.IME_ACTION_NONE && a != EditorInfo.IME_ACTION_UNSPECIFIED; }
    @Override public void enter() {
        flush(); InputConnection ic = getCurrentInputConnection(); if (ic == null) return; EditorInfo e = getCurrentInputEditorInfo();
        if (action()) ic.performEditorAction(e.imeOptions & EditorInfo.IME_MASK_ACTION); else if ((e.inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0) ic.commitText("\n", 1); else sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER); cap();
    }
    @Override public void globe() { flush(); if (!switchToPreviousInputMethod()) getSystemService(InputMethodManager.class).showInputMethodPicker(); }
    private void flush() { raw = ""; InputConnection ic = getCurrentInputConnection(); if (ic != null) ic.finishComposingText(); }
    private void cap() { InputConnection ic = getCurrentInputConnection(); EditorInfo e = getCurrentInputEditorInfo(); keys.auto(!secret && ic != null && e != null && ic.getCursorCapsMode(e.inputType) != 0); }
    @Override public void onUpdateSelection(int os, int oe, int ns, int ne, int cs, int ce) { super.onUpdateSelection(os, oe, ns, ne, cs, ce); if (!raw.isEmpty() && (ns != ce || ne != ce) && ce >= 0) flush(); if (raw.isEmpty()) cap(); }

    // ---- đọc tin vừa copy ----
    private void offer() {
        if (secret || !en.isEmpty()) return; String t = Pane.fresh(this, 90_000); boolean fresh = !t.isEmpty() && !t.equals(done); u.look(read, fresh); u.look(write, !fresh);
        EditorInfo e = getCurrentInputEditorInfo(); if (fresh && Mem.get(this).autoRead && Api.hasKey(this) && e != null && CHAT.contains(e.packageName)) read(t, true);
    }
    private void readClip() { String t = Pane.clip(this, getSystemService(ClipboardManager.class)); if (t.isEmpty()) say("Copy một tin nhắn trước, rồi bấm Đọc tin.", "", false); else read(t.length() > 4000 ? t.substring(0, 4000) : t, false); }
    private void read(String t, boolean auto) {
        stop(); done = t; en = ""; Ui.show(undo, false); Ui.show(read, true); u.look(read, false); u.look(write, true);
        job = Api.go(j -> {
            boolean v = Tr.vietnamese(getApplicationContext(), t); if (v && auto) return ""; j.ui(() -> say("Đang đọc tin…", "", false));
            return Tr.translate(getApplicationContext(), j, t, v, null, null, s -> line.setText(s));
        }, new Api.Done<>() { public void ok(String r) { if (!r.isEmpty()) say(r, "Tin vừa copy: " + t.replace('\n', ' '), false); } public void fail(String m) { done = ""; say(m, "", true); } });
    }
    private void say(String a, String b, boolean bad) { line.setText(a); line.scrollTo(0, 0); line.setTextColor(bad ? u.bad : u.text); sub.setText(b); sub.setSingleLine(b.startsWith("Tin vừa")); sub.setEllipsize(android.text.TextUtils.TruncateAt.END); if (!b.startsWith("Tin vừa")) sub.setMaxLines(3); Ui.show(sub, !b.isEmpty()); Ui.show(card, true); Ui.show(hide, true); }
    private void clear() { stop(); src = en = ""; Ui.show(card, false); Ui.show(hide, false); Ui.show(undo, false); Ui.show(read, !secret); Ui.show(write, !secret); u.look(read, false); u.look(write, true); busy(false); }
    private void busy(boolean on) { write.setEnabled(!on); write.setAlpha(on ? 0.5f : 1); }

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
        stop(); src = t; en = ""; say("Đang dịch…", "", false); busy(true); Ui.show(undo, false); Ui.show(read, true);
        job = Api.go(j -> Tr.translate(getApplicationContext(), j, t.trim(), true, null, null, s -> line.setText(s)), new Api.Done<>() {
            public void ok(String r) {
                busy(false);
                if (!replace(src, r)) { Ui.copy(Ime.this, r); say(r, "Chữ trong ô đã đổi hoặc app không cho thay. Câu tiếng Anh đã được chép, bạn dán vào nhé.", false); return; }
                en = r; Ui.show(undo, true); Ui.show(read, false); say("Đang dịch ngược để bạn kiểm…", "", false);
                side = Api.go(j -> Tr.back(getApplicationContext(), j, r), new Api.Done<>() { public void ok(String v) { say("Người nhận sẽ hiểu: " + v, "", false); } public void fail(String m) { say("Đã đổi sang tiếng Anh, nhưng chưa dịch ngược được.", m, false); } });
            }
            public void fail(String m) { busy(false); say(m, "", true); }
        });
    }
    private void undo() { if (replace(en, src)) clear(); else say("Chữ trong ô đã đổi nên không hoàn tác được.", "", true); }
}
