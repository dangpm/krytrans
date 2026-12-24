package pm.dang.krytrans;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.InputStream;
import java.util.List;
import org.json.JSONObject;

public final class MainActivity extends Activity {
    private Ui u; private Mem mem; private Pane pane; private LinearLayout body; private final TextView[] tabs = new TextView[3]; private int tab; private boolean flipped; private String keyNote = "", packNote = ""; private boolean keyBad; private Api.Job job;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); u = new Ui(this); mem = Mem.get(this); pane = new Pane(this); tab = b != null ? b.getInt("tab") : Api.hasKey(this) ? 0 : 2;
        LinearLayout root = u.col(0), bar = u.row(6); bar.setPadding(u.dp(16), u.dp(8), u.dp(16), u.dp(8)); String[] n = {"Dịch", "Học từ", "Cài đặt"};
        for (int i = 0; i < 3; i++) { int k = i; tabs[i] = u.button(n[i], false, () -> open(k)); bar.addView(tabs[i], Ui.grow()); }
        body = u.col(0); root.addView(body, new LinearLayout.LayoutParams(Ui.FILL, 0, 1)); root.addView(bar, Ui.wide()); setContentView(root);
        root.setOnApplyWindowInsetsListener((v, i) -> { android.graphics.Insets x = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()), k = i.getInsets(WindowInsets.Type.ime()); v.setPadding(x.left, x.top, x.right, Math.max(x.bottom, k.bottom)); Ui.show(bar, k.bottom == 0); return WindowInsets.CONSUMED; });
        open(tab); BubbleService.apply(this);
    }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("tab", tab); }
    @Override protected void onResume() { super.onResume(); BubbleService.inApp(true); if (tab == 2) open(2); }
    @Override protected void onPause() { super.onPause(); BubbleService.inApp(false); }
    @Override protected void onDestroy() { pane.stop(); if (job != null) job.cancel(); super.onDestroy(); }

    private void open(int k) {
        View f = getCurrentFocus(); if (f != null) { f.clearFocus(); getSystemService(InputMethodManager.class).hideSoftInputFromWindow(f.getWindowToken(), 0); }
        tab = k; for (int i = 0; i < 3; i++) { u.look(tabs[i], i == k); tabs[i].setSelected(i == k); }
        int y = body.getChildCount() > 0 && body.getChildAt(0) instanceof ScrollView s && Integer.valueOf(k).equals(s.getTag()) ? s.getScrollY() : 0;
        if (pane.getParent() instanceof android.view.ViewGroup g) g.removeView(pane); body.removeAllViews();
        LinearLayout l = u.col(16); l.setPadding(u.dp(16), u.dp(20), u.dp(16), u.dp(16));
        if (k == 0) { l.addView(u.bold("KryTrans", 28)); l.addView(pane, new LinearLayout.LayoutParams(Ui.FILL, 0, 1)); body.addView(l, new LinearLayout.LayoutParams(Ui.FILL, Ui.FILL)); return; }
        if (k == 1) learn(l); else settings(l);
        ScrollView s = new ScrollView(this); s.setTag(k); s.addView(l); body.addView(s, new LinearLayout.LayoutParams(Ui.FILL, Ui.FILL)); if (y > 0) s.post(() -> s.scrollTo(0, y));
    }

    // ---- học từ ----
    private void learn(LinearLayout l) {
        l.addView(u.bold("Học từ", 28)); JSONObject c = mem.due();
        if (c != null) {
            LinearLayout x = u.cardBox(14); x.addView(u.label("Còn " + mem.dueCount() + " từ cần ôn", 15, u.dim)); x.addView(u.bold(c.optString("term"), 26)); x.addView(u.label(c.optString("example"), 17, u.text));
            if (!flipped) x.addView(u.button("Xem nghĩa", true, () -> { flipped = true; open(1); }), Ui.wide());
            else {
                x.addView(u.bold(c.optString("meaning"), 18)); x.addView(u.label(c.optString("example_vi"), 16, u.dim)); LinearLayout r = u.row(8); String[] n = {"Quên", "Nhớ", "Dễ"};
                for (int i = 0; i < 3; i++) { int g = i; r.addView(u.button(n[i], i == 1, () -> { mem.grade(c, g); flipped = false; open(1); }), Ui.grow()); } x.addView(r, Ui.wide());
            }
            l.addView(x, Ui.wide());
        } else l.addView(u.label(mem.cards.length() == 0 ? "Sổ từ đang trống. Dịch một câu rồi bấm “Học từ” để lưu cụm từ hay gặp, hoặc tra một từ bên dưới." : "Hôm nay ôn xong rồi. Từ đã lưu sẽ quay lại đúng lúc sắp quên.", 16, u.dim));
        LinearLayout a = u.cardBox(12); EditText e = u.field("Tra một từ, tiếng Anh hay tiếng Việt", false); LinearLayout res = u.col(8); a.addView(e, Ui.wide());
        a.addView(u.button("Tra từ", false, () -> {
            String t = e.getText().toString().trim(); if (t.isEmpty()) return; res.removeAllViews(); res.addView(u.label("Đang tra…", 15, u.dim)); if (job != null) job.cancel();
            job = Api.go(j -> Tr.phrases(getApplicationContext(), j, "", t), new Api.Done<>() {
                public void ok(List<JSONObject> p) { res.removeAllViews(); if (p.isEmpty()) res.addView(u.label("Không tra được từ này.", 15, u.dim)); else res.addView(Pane.phrase(u, mem, p.get(0)), Ui.wide()); }
                public void fail(String m) { res.removeAllViews(); res.addView(u.label(m, 15, u.bad)); }
            });
        }), Ui.wide()); a.addView(res, Ui.wide()); l.addView(a, Ui.wide());
        List<JSONObject> all = Mem.list(mem.cards); if (all.isEmpty()) return;
        l.addView(u.bold("Sổ từ (" + all.size() + ")", 20)); LinearLayout x = u.cardBox(16);
        for (int i = all.size() - 1; i >= 0; i--) { JSONObject w = all.get(i); LinearLayout r = u.row(10), t = u.col(2); t.addView(u.bold(w.optString("term"), 17)); t.addView(u.label(w.optString("meaning"), 15, u.dim)); r.addView(t, Ui.grow()); r.addView(u.button("Xoá", false, () -> { mem.dropCard(w.optString("term")); flipped = false; open(1); })); x.addView(r, Ui.wide()); }
        l.addView(x, Ui.wide());
    }

    // ---- cài đặt ----
    private LinearLayout block(LinearLayout l, String t, String d) { LinearLayout x = u.cardBox(12); x.addView(u.bold(t, 19)); if (d != null) x.addView(u.label(d, 15, u.dim)); l.addView(x, Ui.wide()); return x; }
    private boolean imeOn() { for (InputMethodInfo i : getSystemService(InputMethodManager.class).getEnabledInputMethodList()) if (i.getPackageName().equals(getPackageName())) return true; return false; }
    private void launch(Intent i) { try { startActivity(i); } catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); } }

    private void settings(LinearLayout l) {
        boolean has = Api.hasKey(this); l.addView(u.bold(has ? "Cài đặt" : "Chào bạn", 28));
        LinearLayout k = block(l, "API key hoặc mã team", has ? "Đã có, cất trong máy này. Dán mã khác để thay." : "Xin mã team của người quản lý (kt-…), hoặc tạo key ở platform.claude.com (sk-ant-…). Dùng mã team thì câu cần dịch đi qua hub của team; hub không lưu nội dung.");
        EditText e = u.field("Dán mã hoặc cả lời nhắn", false); e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD); e.setContentDescription("Ô nhập mã"); k.addView(e, Ui.wide());
        TextView st = u.label(keyNote, 15, keyBad ? u.bad : u.dim); Ui.show(st, !keyNote.isEmpty());
        k.addView(u.button("Lưu mã", !has, () -> {
            String c = Api.clean(e.getText().toString()); if (c.isEmpty()) return; st.setText("Đang kiểm…"); st.setTextColor(u.dim); Ui.show(st, true); if (job != null) job.cancel();
            job = Api.go(j -> { Api.check(c); Api.saveKey(getApplicationContext(), c); return true; }, new Api.Done<>() {
                public void ok(Boolean v) { keyBad = false; keyNote = (Api.team(c) ? "Mã team" : "API key") + " dùng được."; open(2); }
                public void fail(String m) { st.setText(m); st.setTextColor(u.bad); }
            });
        }), Ui.wide()); k.addView(st);

        boolean can = Settings.canDrawOverlays(this), on = mem.bubble && can;
        LinearLayout b = block(l, "Bong bóng dịch", "Trong WeChat: nhấn giữ tin, chọn Copy, chạm bong bóng là thấy tiếng Việt. Gõ câu trả lời, bấm Chép rồi dán vào ô chat.");
        if (!can) b.addView(u.label("Máy sẽ mở trang quyền. Bật “Hiển thị trên ứng dụng khác” cho KryTrans rồi quay lại.", 15, u.dim));
        b.addView(u.button(!can ? "Cho phép bong bóng" : on ? "Tắt bong bóng" : "Bật bong bóng", !on, () -> {
            if (!can) { mem.bubble = true; mem.save(); launch(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))); return; }
            mem.bubble = !on; mem.save(); BubbleService.apply(this); if (mem.bubble && Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1); open(2);
        }), Ui.wide());
        if (on && "Xiaomi".equalsIgnoreCase(Build.MANUFACTURER)) {
            b.addView(u.label("Máy Xiaomi hay tắt app chạy nền. Vào trang app, bật Tự khởi chạy và đặt Tiết kiệm pin là Không hạn chế.", 15, u.dim));
            b.addView(u.button("Mở trang app", false, () -> launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())))), Ui.wide());
        }
        if (can && mem.bubble) BubbleService.apply(this);

        boolean ime = imeOn();
        LinearLayout i = block(l, "Bàn phím KryTrans", "Gõ, đọc tin và dịch trên cùng một bàn phím. Copy tin tiếng Anh là thấy tiếng Việt ngay trên bàn phím. Gõ tiếng Việt rồi bấm Dịch sang Anh, câu trong ô đổi tại chỗ.");
        i.addView(u.label("Khi bật, máy sẽ cảnh báo bàn phím có thể đọc chữ bạn gõ. Chữ bạn gõ ở lại trong máy, chỉ được gửi đi khi bạn bấm Dịch, đổi giọng, dịch câu mẫu hoặc tra từ.", 15, u.dim));
        i.addView(u.button(ime ? "1. Đã bật trong máy" : "1. Bật bàn phím KryTrans", !ime, () -> launch(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))), Ui.wide());
        i.addView(u.button("2. Chọn làm bàn phím chính", ime, () -> getSystemService(InputMethodManager.class).showInputMethodPicker()), Ui.wide());
        i.addView(u.button(mem.autoRead ? "Tự dịch tin vừa copy: đang bật" : "Tự dịch tin vừa copy: đang tắt", false, () -> { mem.autoRead = !mem.autoRead; mem.save(); open(2); }), Ui.wide());
        i.addView(u.button(mem.keepClips ? "Lịch sử copy: đang bật" : "Lịch sử copy: đang tắt", false, () -> { mem.keepClips = !mem.keepClips; if (!mem.keepClips) mem.clearClips(true); mem.save(); open(2); }), Ui.wide());
        i.addView(u.field("Gõ thử ở đây", true), Ui.wide());

        LinearLayout g = block(l, "Gõ tắt", "Gõ chữ bên trái rồi bấm dấu cách, bàn phím thay bằng chữ bên phải. Bấm Xoá ngay sau đó để lấy lại.");
        EditText sh = area(g, "Mỗi dòng một cặp", mem.shorts, "stk = số tài khoản của bạn");
        TextView[] sg = new TextView[1]; sg[0] = u.button("Lưu gõ tắt", false, () -> { mem.shorts = sh.getText().toString().trim(); mem.save(); sg[0].setText("Đã lưu gõ tắt"); sg[0].postDelayed(() -> sg[0].setText("Lưu gõ tắt"), 1500); }); g.addView(sg[0], Ui.wide());

        block(l, "Cách khác", "Bôi đen chữ ở app bất kỳ rồi chọn KryTrans trong menu. Hoặc thêm ô KryTrans vào bảng cài đặt nhanh, chép tin rồi chạm vào ô đó.");

        LinearLayout m = block(l, "Dịch bằng", null), r = u.row(8); boolean s = mem.model.equals(Api.SONNET);
        r.addView(u.button("Sonnet, tự nhiên", s, () -> { mem.model = Api.SONNET; mem.save(); open(2); }), Ui.grow()); r.addView(u.button("Haiku, rẻ", !s, () -> { mem.model = Api.HAIKU; mem.save(); open(2); }), Ui.grow()); m.addView(r, Ui.wide());

        LinearLayout t = block(l, "Bộ nhớ", "App dịch theo những điều này.");
        EditText ab = area(t, "Về bạn", mem.about, "Bạn làm gì, hay nhắn với ai"), sy = area(t, "Giọng văn", mem.style, ""), te = area(t, "Từ điển, mỗi dòng một cặp", mem.termText(), "bảng hiệu = signage");
        TextView[] sv = new TextView[1]; sv[0] = u.button("Lưu bộ nhớ", false, () -> { mem.about = ab.getText().toString().trim(); mem.style = sy.getText().toString().trim(); mem.setTerms(te.getText().toString()); sv[0].setText("Đã lưu"); sv[0].postDelayed(() -> sv[0].setText("Lưu bộ nhớ"), 1500); }); t.addView(sv[0], Ui.wide());
        t.addView(u.button("Nạp file bộ từ từ bản Mac", false, () -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 7)), Ui.wide()); if (!packNote.isEmpty()) t.addView(u.label(packNote, 15, u.dim));
        List<JSONObject> rules = Mem.list(mem.rules);
        if (!rules.isEmpty()) { LinearLayout x = block(l, "Điều đã học từ góp ý", null); for (JSONObject o : rules) { LinearLayout w = u.row(10); w.addView(u.label(o.optString("text"), 16, u.text), Ui.grow()); w.addView(u.button("Xoá", false, () -> { mem.dropRule(o.optString("text")); open(2); })); x.addView(w, Ui.wide()); } }
        block(l, "Riêng tư", "Câu cần dịch và vài câu trong 30 phút gần nhất được gửi tới Claude, qua hub nếu dùng mã team. Khi chạm bong bóng, hoặc khi mở bàn phím KryTrans trong app nhắn tin, app dịch chữ bạn vừa copy, trừ thứ được đánh dấu là mật khẩu hay mã OTP. Lịch sử copy, câu mẫu và gõ tắt chỉ nằm trong máy; tắt lịch sử copy là xoá sạch. App không tự gửi tin.");
        l.addView(u.label("KryTrans " + ver() + " thử nghiệm", 14, u.dim));
    }
    private String ver() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; } }
    private EditText area(LinearLayout l, String t, String v, String h) { l.addView(u.label(t, 15, u.text)); EditText e = u.field(h, true); e.setText(v); e.setContentDescription(t); l.addView(e, Ui.wide()); return e; }

    @Override protected void onActivityResult(int q, int r, Intent d) {
        super.onActivityResult(q, r, d); if (q != 7 || r != RESULT_OK || d == null || d.getData() == null) return;
        try (InputStream s = getContentResolver().openInputStream(d.getData())) { packNote = "Đã nạp " + mem.importTeam(Api.read(s, 1_000_000)) + " mục mới."; }
        catch (Exception e) { packNote = "File này không phải bộ từ của KryTrans."; }
        open(2);
    }
}
