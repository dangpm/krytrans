package pm.dang.krytrans;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Bộ nhớ trên máy: giọng văn, từ điển, luật, câu ưng ý, sổ từ. Dùng trên luồng giao diện; luồng nền nhận bản chụp qua Tr. */
final class Mem {
    static final String STYLE = "Thân thiện, ngắn gọn, tự nhiên như người bản xứ nhắn tin. Lịch sự vừa đủ, không sáo rỗng.";
    static final long DAY = 86_400_000L;
    static final int[] DAYS = {1, 3, 7, 16, 35, 90, 180};
    private static Mem one;
    private final SharedPreferences p;
    static final String SHORTS = "dc = được\nko = không\ncx = cũng\nmn = mọi người\nntn = như thế nào";
    String about, style, model, tone, shorts; boolean bubble, autoRead, keepClips; private long clipAt;
    final JSONArray terms, rules, examples, cards, snips, clips;
    private record Turn(String source, String target, long at) {}
    private final ArrayDeque<Turn> turns = new ArrayDeque<>();   // chỉ nằm trong RAM

    static synchronized Mem get(Context c) { if (one == null) one = new Mem(c.getApplicationContext()); return one; }
    private Mem(Context c) {
        p = c.getSharedPreferences("memory", Context.MODE_PRIVATE);
        about = p.getString("about", ""); style = p.getString("style", STYLE); model = p.getString("model", Api.SONNET); bubble = p.getBoolean("bubble", false); autoRead = p.getBoolean("autoRead", true);
        tone = p.getString("tone", ""); shorts = p.getString("shorts", SHORTS); keepClips = p.getBoolean("keepClips", true); clipAt = p.getLong("clipAt", 0); clips = arr("clips"); snips = arr("snips");
        if (!p.contains("snips")) { snips.put(obj("vi", "Cảm ơn bạn nhiều nhé", "en", "Thanks so much!")); snips.put(obj("vi", "Để mình kiểm tra rồi báo lại nhé", "en", "Let me check and get back to you.")); snips.put(obj("vi", "Mình đang trên đường tới", "en", "I'm on my way.")); }
        terms = arr("terms"); rules = arr("rules"); examples = arr("examples"); cards = arr("cards");
    }
    private JSONArray arr(String k) { try { return new JSONArray(p.getString(k, "[]")); } catch (JSONException e) { return new JSONArray(); } }
    synchronized void save() {
        p.edit().putString("about", about).putString("style", style).putString("model", model).putBoolean("bubble", bubble).putBoolean("autoRead", autoRead)
            .putString("tone", tone).putString("shorts", shorts).putBoolean("keepClips", keepClips).putLong("clipAt", clipAt).putString("clips", clips.toString()).putString("snips", snips.toString())
            .putString("terms", terms.toString()).putString("rules", rules.toString()).putString("examples", examples.toString()).putString("cards", cards.toString()).apply();
    }
    static List<JSONObject> list(JSONArray a) { List<JSONObject> l = new ArrayList<>(); for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (o != null) l.add(o); } return l; }
    static JSONObject obj(String... kv) { JSONObject o = new JSONObject(); try { for (int i = 0; i < kv.length; i += 2) o.put(kv[i], kv[i + 1]); } catch (JSONException ignored) { } return o; }
    private static int find(JSONArray a, String k, String v) { for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (o != null && o.optString(k).equalsIgnoreCase(v)) return i; } return -1; }

    synchronized void remember(String s, String t) { turns.add(new Turn(cut(s), cut(t), System.currentTimeMillis())); if (turns.size() > 40) turns.poll(); }
    private static String cut(String s) { return s.length() > 400 ? s.substring(0, 400) : s; }
    synchronized void forget() { turns.clear(); }

    synchronized boolean addRule(String t) { if (find(rules, "text", t) >= 0) return false; rules.put(obj("text", t)); if (rules.length() > 80) rules.remove(0); save(); return true; }
    synchronized void dropRule(String t) { int i = find(rules, "text", t); if (i >= 0) { rules.remove(i); save(); } }
    synchronized void approve(String s, String t) { int i = find(examples, "source", s); if (i >= 0) examples.remove(i); examples.put(obj("source", s, "target", t)); if (examples.length() > 200) examples.remove(0); save(); }
    synchronized void setTerms(String lines) {
        while (terms.length() > 0) terms.remove(0);
        for (String l : lines.split("\n")) { String[] x = l.split("=", 2); if (!x[0].isBlank()) terms.put(obj("source", x[0].trim(), "target", x.length > 1 ? x[1].trim() : "")); }
        save();
    }
    synchronized String termText() { StringBuilder b = new StringBuilder(); for (JSONObject t : list(terms)) b.append(t.optString("source")).append(t.optString("target").isEmpty() ? "" : " = " + t.optString("target")).append('\n'); return b.toString().trim(); }

    // ---- cho bàn phím ----
    /** Chữ tắt thì trả về chữ đầy đủ, không có thì null. */
    String full(String... keys) { for (String l : shorts.split("\n")) { String[] x = l.split("=", 2); if (x.length == 2 && !x[1].isBlank()) for (String k : keys) if (!k.isEmpty() && x[0].trim().equalsIgnoreCase(k)) return x[1].trim(); } return null; }
    synchronized void addSnip(String v, String e) { int i = find(snips, "vi", v); if (i >= 0) snips.remove(i); snips.put(obj("vi", v, "en", e)); save(); }
    synchronized void dropSnip(String v) { int i = find(snips, "vi", v); if (i >= 0) { snips.remove(i); save(); } }
    /** Mã OTP, khoá và mật khẩu thì không giữ, kể cả khi app nguồn quên đánh dấu. */
    static boolean secretLike(String t) { return t.matches("\\d{4,8}") || t.matches("(sk|kt|ghp|ol_api|eyJ)[-_A-Za-z0-9.]{8,}") || t.matches("(?!https?:)(?=.*[0-9])(?=.*[A-Za-z])[^\\s/@]{12,}"); }
    synchronized void addClip(String t, long at) {
        if (!keepClips || at <= clipAt) return; clipAt = at; if (t.isEmpty() || t.length() > 4000 || secretLike(t)) return;
        int i = find(clips, "text", t); JSONObject o = i >= 0 ? (JSONObject) clips.remove(i) : obj("text", t); clips.put(o); int free = 0;
        for (int k = clips.length() - 1; k >= 0; k--) if (!clips.optJSONObject(k).optBoolean("pin") && ++free > 20) clips.remove(k); save();
    }
    synchronized void pinClip(JSONObject o) { try { o.put("pin", !o.optBoolean("pin")); } catch (JSONException ignored) { } save(); }
    synchronized void dropClip(String t) { int i = find(clips, "text", t); if (i >= 0) { clips.remove(i); save(); } }
    synchronized void clearClips(boolean all) { for (int k = clips.length() - 1; k >= 0; k--) if (all || !clips.optJSONObject(k).optBoolean("pin")) clips.remove(k); save(); }

    // ---- sổ từ, ôn giãn cách ----
    synchronized boolean hasCard(String t) { return find(cards, "term", t) >= 0; }
    synchronized void addCard(JSONObject ph) { if (hasCard(ph.optString("term"))) return; try { cards.put(new JSONObject(ph.toString()).put("due", System.currentTimeMillis()).put("level", 0)); } catch (JSONException ignored) { } save(); }
    synchronized void dropCard(String t) { int i = find(cards, "term", t); if (i >= 0) { cards.remove(i); save(); } }
    synchronized JSONObject due() { JSONObject b = null; long now = System.currentTimeMillis(); for (JSONObject c : list(cards)) if (c.optLong("due") <= now && (b == null || c.optLong("due") < b.optLong("due"))) b = c; return b; }
    synchronized int dueCount() { int n = 0; long now = System.currentTimeMillis(); for (JSONObject c : list(cards)) if (c.optLong("due") <= now) n++; return n; }
    /** step: 0 quên, 1 nhớ, 2 dễ. */
    synchronized void grade(JSONObject c, int step) {
        try {
            int lv = step == 0 ? 0 : c.optInt("level") + step; c.put("level", lv);
            c.put("due", System.currentTimeMillis() + (step == 0 ? 600_000L : DAYS[Math.min(lv - 1, DAYS.length - 1)] * DAY));
        } catch (JSONException ignored) { }
        save();
    }

    /** Nạp file bộ từ xuất từ bản Mac. Trả về số mục mới. */
    synchronized int importTeam(String raw) throws JSONException {
        JSONObject o = new JSONObject(raw); JSONArray t = o.getJSONArray("terms"), r = o.getJSONArray("rules"); int n = 0;
        style = o.getString("style");
        for (JSONObject x : list(t)) if (!x.optString("source").isEmpty() && find(terms, "source", x.optString("source")) < 0) { terms.put(obj("source", x.optString("source"), "target", x.optString("target"))); n++; }
        for (JSONObject x : list(r)) if (!x.optString("text").isEmpty() && find(rules, "text", x.optString("text")) < 0) { rules.put(obj("text", x.optString("text"))); n++; }
        save(); return n;
    }

    // ---- phần đưa vào câu lệnh ----
    private static Set<String> words(String s) { Set<String> w = new HashSet<>(); for (String x : s.toLowerCase().split("[^\\p{L}\\p{N}]+")) if (x.length() > 1) w.add(x); return w; }
    static double near(String a, String b) { Set<String> x = words(a), y = words(b); if (x.isEmpty() || y.isEmpty()) return 0; int m = Math.min(x.size(), y.size()); x.retainAll(y); return (double) x.size() / m; }

    synchronized String prompt(String text) {
        StringBuilder s = new StringBuilder();
        if (!about.isEmpty()) s.append("\n\n<about_user>\n").append(about).append("\n</about_user>");
        if (!style.isEmpty()) s.append("\n\n<style>\n").append(style).append("\n</style>");
        if (rules.length() > 0) { s.append("\n\nRules learned from the user's corrections. Follow them; a later rule wins over an earlier one:\n<rules>"); for (JSONObject r : list(rules)) s.append("\n- ").append(r.optString("text")); s.append("\n</rules>"); }
        if (terms.length() > 0) {
            s.append("\n\nAlways use these terms (applies in both directions):\n<glossary>");
            for (JSONObject t : list(terms)) s.append('\n').append(t.optString("source")).append(" = ").append(t.optString("target").isEmpty() ? t.optString("source") + " (keep as is)" : t.optString("target"));
            s.append("\n</glossary>");
        }
        StringBuilder ex = new StringBuilder(); int n = 0; List<JSONObject> l = list(examples);
        for (int i = l.size() - 1; i >= 0 && n < 12; i--) { String a = l.get(i).optString("source"), b = l.get(i).optString("target"); if (i >= l.size() - 4 || Math.max(near(a, text), near(b, text)) > 0.2) { ex.append(n++ > 0 ? "\n\n" : "").append(a).append("\n→ ").append(b); } }
        if (n > 0) s.append("\n\nTranslations the user approved. Match their wording and tone:\n<approved>\n").append(ex).append("\n</approved>");
        StringBuilder rc = new StringBuilder(); List<Turn> all = new ArrayList<>(turns); long old = System.currentTimeMillis() - 1_800_000L;
        for (Turn t : all.subList(Math.max(0, all.size() - 6), all.size())) if (t.at > old) rc.append(rc.length() > 0 ? "\n\n" : "").append(t.source).append("\n→ ").append(t.target);
        if (rc.length() > 0) s.append("\n\nRecent messages in this conversation, oldest first, only to resolve references:\n<recent>\n").append(rc).append("\n</recent>");
        return s.toString();
    }
}
