package pm.dang.krytrans;

import android.inputmethodservice.InputMethodService;
import android.text.InputType;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** "Bàn phím" chỉ có một việc: đổi câu tiếng Việt đang nằm trong ô sang tiếng Anh, ngay tại chỗ, trong mọi app. */
public final class Ime extends InputMethodService {
    private Ui u; private TextView line, back, main, undo; private Api.Job job, side; private String src = "", en = ""; private boolean fresh, secret;
    @Override public void onCreate() { super.onCreate(); fresh = true; }
    @Override public boolean onEvaluateFullscreenMode() { return false; }
    @Override public View onCreateInputView() {
        u = new Ui(this); LinearLayout l = u.col(12); l.setBackgroundColor(u.bg); l.setPadding(u.dp(16), u.dp(16), u.dp(16), u.dp(16));
        line = u.label("", 18, u.text); line.setMaxLines(5); back = u.label("", 15, u.dim); back.setMaxLines(4); l.addView(line, Ui.wide()); l.addView(back, Ui.wide());
        LinearLayout r = u.row(8); undo = u.button("Hoàn tác", false, this::undo); main = u.button("Dịch sang tiếng Anh", true, this::press); r.addView(undo); r.addView(main, Ui.grow()); l.addView(r, Ui.wide());
        l.addView(u.button("Về bàn phím để gõ", false, this::leave), Ui.wide());
        l.setOnApplyWindowInsetsListener((v, i) -> { v.setPadding(u.dp(16), u.dp(16), u.dp(16), u.dp(16) + i.getInsets(WindowInsets.Type.navigationBars() | WindowInsets.Type.tappableElement()).bottom); return i; });
        return l;
    }
    @Override public void onStartInputView(EditorInfo e, boolean restarting) {
        super.onStartInputView(e, restarting); if (restarting && !en.isEmpty()) return;
        int cls = e.inputType & InputType.TYPE_MASK_CLASS, v = e.inputType & InputType.TYPE_MASK_VARIATION;
        secret = cls != InputType.TYPE_CLASS_TEXT || v == InputType.TYPE_TEXT_VARIATION_PASSWORD || v == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD || v == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;
        reset(); boolean go = fresh && !secret && !read().isBlank(); fresh = false; if (go) press();
    }
    @Override public void onFinishInputView(boolean f) { super.onFinishInputView(f); stop(); }
    private void stop() { if (job != null) job.cancel(); if (side != null) side.cancel(); }
    private void reset() {
        stop(); src = en = ""; Ui.show(undo, false); Ui.show(back, false); Ui.show(main, !secret); main.setText("Dịch sang tiếng Anh"); ready(true); line.setTextColor(u.text);
        line.setText(secret ? "Ô này không dịch được (mật khẩu hoặc số)." : read().isBlank() ? "Ô đang trống. Về bàn phím gõ tiếng Việt, rồi quay lại đây." : "Đổi câu trong ô sang tiếng Anh.");
    }
    private void ready(boolean on) { main.setEnabled(on); main.setAlpha(on ? 1 : 0.5f); }

    private String read() {
        InputConnection ic = getCurrentInputConnection(); if (ic == null || secret) return "";
        ExtractedText t = ic.getExtractedText(new ExtractedTextRequest(), 0); if (t != null && t.text != null && t.startOffset == 0) return t.text.toString();
        CharSequence a = ic.getTextBeforeCursor(8000, 0), s = ic.getSelectedText(0), b = ic.getTextAfterCursor(8000, 0); return (a == null ? "" : a.toString()) + (s == null ? "" : s) + (b == null ? "" : b);
    }
    /** Chỉ thay khi chữ trong ô vẫn đúng là câu đã dịch, và đọc lại để chắc đã vào. */
    private boolean replace(String old, String now) {
        InputConnection ic = getCurrentInputConnection(); if (ic == null || !read().equals(old)) return false;
        ic.beginBatchEdit(); ic.finishComposingText();
        if (!ic.setSelection(0, old.length())) ic.performContextMenuAction(android.R.id.selectAll);
        ic.commitText(now, 1); ic.endBatchEdit(); return read().equals(now);
    }
    private void press() {
        if (!en.isEmpty()) { leave(); return; }
        String t = read(); if (t.isBlank()) { reset(); return; }
        stop(); src = t; line.setTextColor(u.text); line.setText("Đang dịch…"); ready(false); Ui.show(back, false);
        job = Api.go(j -> Tr.translate(getApplicationContext(), j, t.trim(), true, null, null, s -> line.setText(s)), new Api.Done<>() {
            public void ok(String r) {
                ready(true); line.setText(r);
                if (!replace(src, r)) { Ui.copy(Ime.this, r); back.setText("App này không cho thay chữ. Câu tiếng Anh đã được chép, bạn dán vào nhé."); Ui.show(back, true); return; }
                en = r; Ui.show(undo, true); main.setText("Xong, về bàn phím"); back.setText("Đang dịch ngược để bạn kiểm…"); Ui.show(back, true);
                side = Api.go(j -> Tr.back(getApplicationContext(), j, r), new Api.Done<>() { public void ok(String v) { back.setText("Người nhận sẽ hiểu: " + v); } public void fail(String m) { back.setText("Chưa dịch ngược được. " + m); } });
            }
            public void fail(String m) { ready(true); line.setTextColor(u.bad); line.setText(m); main.setText("Dịch lại"); }
        });
    }
    private void undo() { if (replace(en, src)) reset(); else { back.setText("Chữ trong ô đã đổi nên không hoàn tác được."); Ui.show(back, true); } }
    private void leave() { if (!switchToPreviousInputMethod()) getSystemService(InputMethodManager.class).showInputMethodPicker(); }
    @Override public void onDestroy() { stop(); super.onDestroy(); }
}
