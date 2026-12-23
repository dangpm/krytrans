package pm.dang.krytrans;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;
import org.json.JSONObject;

/** Khung dịch dùng chung: trong app, bong bóng, menu bôi đen, chia sẻ. */
final class Pane extends LinearLayout {
    interface Sink { void put(String s); }
    private final Ui u; private final Mem mem;
    final EditText input; private final TextView go, dir, out, back, status, paste, copy, swap, reply; private final LinearLayout result, extra;
    private Boolean force; private boolean toEn = true; private String src = "", got = "";
    private Api.Job job, side, learn; private TextToSpeech tts;
    /** Có thì hiện nút đưa câu dịch vào ô đang gõ. */ Sink into; /** Chép xong thì làm gì (đóng bong bóng). */ Runnable afterCopy;

    Pane(Context c) {
        super(c); u = new Ui(c); mem = Mem.get(c); setOrientation(VERTICAL);
        ScrollView sv = new ScrollView(c); sv.setFillViewport(false); LinearLayout l = u.col(12); sv.addView(l); addView(sv, new LayoutParams(Ui.FILL, Ui.WRAP));
        input = u.field("Gõ tiếng Việt, hoặc dán tin tiếng Anh", true); input.setMinLines(2); input.setGravity(android.view.Gravity.TOP);
        l.addView(input, Ui.wide());
        LinearLayout r = u.row(8); paste = u.button("Dán", false, this::pasteNow); dir = u.button("Tự nhận", false, this::turn); go = u.button("Dịch", true, () -> run(null, null));
        dir.setContentDescription("Chiều dịch: tự nhận"); r.addView(paste); r.addView(dir); r.addView(go, Ui.grow()); l.addView(r, Ui.wide());
        status = u.label("", 15, u.dim); l.addView(status); status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE); Ui.show(status, false);

        result = u.cardBox(14); out = u.label("", 20, u.text); out.setTextIsSelectable(true); back = u.label("", 15, u.dim); result.addView(out); result.addView(back);
        LinearLayout a = u.row(8); copy = u.button("Chép", true, this::doCopy); swap = u.button("Thay vào ô", true, () -> { if (into != null) into.put(got); }); reply = u.button("Trả lời", false, this::answer);
        a.addView(swap, Ui.grow()); a.addView(reply, Ui.grow()); a.addView(copy, Ui.grow()); result.addView(a, Ui.wide());
        LinearLayout b = u.row(8); b.addView(u.button("Góp ý", false, this::feedback), Ui.grow()); b.addView(u.button("Học từ", false, this::words), Ui.grow()); b.addView(u.button("Nghe", false, this::speak), Ui.grow()); result.addView(b, Ui.wide());
        extra = u.col(12); result.addView(extra, Ui.wide()); l.addView(result, Ui.wide()); Ui.show(result, false); Ui.show(extra, false);
    }

    private void turn() {
        force = force == null ? Boolean.TRUE : force ? Boolean.FALSE : null; dir.setText(force == null ? "Tự nhận" : force ? "Sang Anh" : "Sang Việt"); dir.setContentDescription("Chiều dịch: " + dir.getText());
    }
    void set(String t) { input.setText(t); input.setSelection(input.length()); }
    void start(String t) { set(t); run(null, null); }

    /** Chỉ tự dịch chữ vừa chép trong 1 phút, có khoảng trắng và không bị app nguồn đánh dấu nhạy cảm (mật khẩu, mã OTP). */
    static String fresh(Context c, long maxAge) {
        ClipboardManager m = c.getSystemService(ClipboardManager.class); ClipDescription d = m.getPrimaryClipDescription();
        if (d == null || !(d.hasMimeType("text/plain") || d.hasMimeType("text/html")) || System.currentTimeMillis() - d.getTimestamp() > maxAge) return "";
        if (d.getExtras() != null && d.getExtras().getBoolean("android.content.extra.IS_SENSITIVE")) return "";
        if ("KryTrans".contentEquals(d.getLabel() == null ? "" : d.getLabel())) return "";
        String t = clip(c, m); return t.length() < 4 || t.length() > 4000 || !t.contains(" ") ? "" : t;
    }
    boolean fromClipboard() { String t = fresh(getContext(), 60_000); if (t.isEmpty()) return false; start(t); return true; }
    static String clip(Context c, ClipboardManager m) { ClipData d = m.getPrimaryClip(); CharSequence t = d == null || d.getItemCount() == 0 ? null : d.getItemAt(0).coerceToText(c); return t == null ? "" : t.toString().trim(); }
    private void pasteNow() { String t = clip(getContext(), getContext().getSystemService(ClipboardManager.class)); if (t.isEmpty()) say("Chưa có chữ nào vừa chép.", true); else start(t); }

    private void say(String s, boolean bad) { status.setText(s); status.setTextColor(bad ? u.bad : u.dim); Ui.show(status, !s.isEmpty()); }
    private void hideKeys() { getContext().getSystemService(InputMethodManager.class).hideSoftInputFromWindow(getWindowToken(), 0); }
    void stop() { if (job != null) job.cancel(); if (side != null) side.cancel(); if (learn != null) learn.cancel(); if (tts != null) { tts.shutdown(); tts = null; } }

    private void run(String bad, String why) {
        String t = bad == null ? input.getText().toString().trim() : src; if (t.isEmpty()) { say("Gõ hoặc dán câu cần dịch trước nhé.", true); return; }
        if (job != null) job.cancel(); if (side != null) side.cancel(); if (learn != null) learn.cancel();
        src = t; got = ""; hideKeys(); clearExtra(); Ui.show(result, false); say("Đang dịch…", false); go.setEnabled(false); go.setAlpha(0.5f);
        Context c = getContext().getApplicationContext(); Boolean f = bad == null ? force : Boolean.valueOf(toEn);
        job = Api.go(j -> {
            boolean en = f != null ? f : Tr.vietnamese(c, t); j.ui(() -> toEn = en);
            return Tr.translate(c, j, t, en, bad, why, s -> { out.setText(s); Ui.show(back, false); show(false); say("", false); });
        }, new Api.Done<>() {
            public void ok(String r) { ready(); got = r; out.setText(r); say("", false); show(true); if (toEn) check(r); if (bad != null) learnRule(t, bad, why); }
            public void fail(String m) { ready(); Ui.show(result, false); say(m, true); }
        });
    }
    private void ready() { go.setEnabled(true); go.setAlpha(1); }
    private void show(boolean done) { Ui.show(result, true); for (int i = 2; i < 4; i++) Ui.show(result.getChildAt(i), done); Ui.show(swap, into != null); Ui.show(copy, true); boolean ans = !toEn && into == null; u.look(copy, into == null && !ans); u.look(reply, ans); Ui.show(reply, ans); }
    private void check(String en) {
        back.setText("Đang dịch ngược để bạn kiểm…"); Ui.show(back, true); Context c = getContext().getApplicationContext();
        side = Api.go(j -> Tr.back(c, j, en), new Api.Done<>() { public void ok(String v) { back.setText("Người nhận sẽ hiểu: " + v); } public void fail(String m) { back.setText("Chưa dịch ngược được. " + m); } });
    }
    private void doCopy() { if (got.isEmpty()) return; Ui.copy(getContext(), got); copy.setText("Đã chép"); copy.postDelayed(() -> copy.setText("Chép"), 1500); if (afterCopy != null && toEn) copy.postDelayed(afterCopy, 250); }
    private void answer() { set(""); force = null; input.requestFocus(); Ui.show(result, false); input.post(() -> getContext().getSystemService(InputMethodManager.class).showSoftInput(input, 0)); }

    private void clearExtra() { extra.removeAllViews(); Ui.show(extra, false); }
    private void note(String s, boolean bad) { extra.removeAllViews(); extra.addView(u.label(s, 15, bad ? u.bad : u.dim)); Ui.show(extra, true); }
    private void feedback() {
        clearExtra(); if (got.isEmpty()) return; EditText e = u.field("Chưa đúng chỗ nào? Ví dụ: nghe hơi gắt", false); e.setImeOptions(EditorInfo.IME_ACTION_DONE); String bad = got;
        Runnable send = () -> { String w = e.getText().toString().trim(); if (!w.isEmpty()) run(bad, w); };
        e.setOnEditorActionListener((v, a, k) -> { send.run(); return true; });
        LinearLayout r = u.row(8); r.addView(u.button("Câu này ưng ý", false, () -> { mem.approve(src, bad); note("Đã nhớ. Lần sau dịch theo giọng này.", false); }), Ui.grow()); r.addView(u.button("Sửa lại", true, send), Ui.grow());
        extra.addView(e, Ui.wide()); extra.addView(r, Ui.wide()); Ui.show(extra, true); e.requestFocus();
    }
    private void learnRule(String s, String bad, String why) {
        note("Đang rút kinh nghiệm…", false); Context c = getContext().getApplicationContext();
        learn = Api.go(j -> Tr.rule(c, j, s, bad, why), new Api.Done<>() {
            public void ok(String r) {
                if (r.isEmpty() || !mem.addRule(r)) { note("Đã sửa. Góp ý chỉ đúng riêng câu này nên không lưu thành luật.", false); return; }
                note("Đã nhớ: " + r, false); extra.addView(u.button("Bỏ luật này", false, () -> { mem.dropRule(r); note("Đã bỏ luật đó.", false); }));
            }
            public void fail(String m) { note("Đã sửa câu này, nhưng chưa lưu được thành luật. " + m, true); }
        });
    }
    private void words() {
        if (got.isEmpty()) return; note("Đang chọn từ đáng học…", false); String en = toEn ? got : src; Context c = getContext().getApplicationContext(); if (learn != null) learn.cancel();
        learn = Api.go(j -> Tr.phrases(c, j, en, null), new Api.Done<>() {
            public void ok(List<JSONObject> l) { if (l.isEmpty()) { note("Câu này không có từ nào đáng học thêm.", false); return; } extra.removeAllViews(); for (JSONObject p : l) extra.addView(phrase(u, mem, p), Ui.wide()); }
            public void fail(String m) { note(m, true); }
        });
    }
    static View phrase(Ui u, Mem mem, JSONObject p) {
        String t = p.optString("term"); LinearLayout r = u.row(10), x = u.col(2); x.addView(u.bold(t, 17)); x.addView(u.label(p.optString("meaning"), 15, u.dim)); r.addView(x, Ui.grow());
        TextView[] b = new TextView[1]; b[0] = u.button(mem.hasCard(t) ? "Đã lưu" : "Lưu", false, () -> { if (mem.hasCard(t)) mem.dropCard(t); else mem.addCard(p); b[0].setText(mem.hasCard(t) ? "Đã lưu" : "Lưu"); });
        r.addView(b[0]); return r;
    }
    private void speak() {
        String en = toEn ? got : src; if (en.isEmpty()) return;
        if (tts != null) { tts.speak(en, TextToSpeech.QUEUE_FLUSH, null, "k"); return; }
        tts = new TextToSpeech(getContext().getApplicationContext(), s -> { if (tts == null) return; if (s == TextToSpeech.SUCCESS && tts.setLanguage(Tr.en()) >= 0) tts.speak(en, TextToSpeech.QUEUE_FLUSH, null, "k"); else note("Máy chưa có giọng đọc tiếng Anh.", true); });
    }
}
