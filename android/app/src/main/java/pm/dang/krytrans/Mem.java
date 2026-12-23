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
    String about, style, model; boolean bubble, autoRead;
    final JSONArray terms, rules, examples, cards;
    private record Turn(String source, String target, long at) {}
    private final ArrayDeque<Turn> turns = new ArrayDeque<>();   // chỉ nằm trong RAM

    static synchronized Mem get(Context c) { if (one == null) one = new Mem(c.getApplicationContext()); return one; }
    private Mem(Context c) {
        p = c.getSharedPreferences("memory", Context.MODE_PRIVATE);
        about = p.getString("about", ""); style = p.getString("style", STYLE); model = p.getString("model", Api.SONNET); bubble = p.getBoolean("bubble", false); autoRead = p.getBoolean("autoRead", true);
        terms = arr("terms"); rules = arr("rules"); examples = arr("examples"); cards = arr("cards");
    }
    private JSONArray arr(String k) { try { return new JSONArray(p.getString(k, "[]")); } catch (JSONException e) { return new JSONArray(); } }
    synchronized void save() {
        p.edit().putString("about", about).putString("style", style).putString("model", model).putBoolean("bubble", bubble).putBoolean("autoRead", autoRead)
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
