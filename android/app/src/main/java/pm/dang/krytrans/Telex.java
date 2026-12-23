package pm.dang.krytrans;

/** Gõ Telex. Nhận các phím đã gõ của một từ, trả về chữ hiển thị. Không thành âm tiết Việt thì giữ nguyên phím gõ. */
final class Telex {
    private static final String[] INIT = {"b", "c", "ch", "d", "đ", "g", "gh", "gi", "h", "k", "kh", "l", "m", "n", "ng", "ngh", "nh", "p", "ph", "qu", "r", "s", "t", "th", "tr", "v", "x"};
    static final String[] RHYME = ("a ac ach ai am an ang anh ao ap at au ay ăc ăm ăn ăng ăp ăt âc âm ân âng âp ât âu ây e ec em en eng eo ep et ê êch êm ên ênh êp êt êu "
        + "i ia ich im in inh ip it iu iêc iêm iên iêng iêp iêt iêu o oc oi om on ong op ot ooc oong oa oac oach oai oam oan oang oanh oao oap oat oay oăc oăm oăn oăng oăt oe oen oeo oet "
        + "ô ôc ôi ôm ôn ông ôp ôt ơ ơi ơm ơn ơp ơt u ua uc ui um un ung up ut uân uâng uât uây uê uêch uênh uôc uôi uôm uôn uông uôt uơ uy uya uych uynh uyt uyu uyên uyêt uyn uyp "
        + "ư ưa ưc ưi ưm ưn ưng ưt ưu ươc ươi ươm ươn ương ươp ươt ươu y yêm yên yêng yêt yêu").split(" ");
    private static final String[] TONED = {"aàảãáạ", "ăằẳẵắặ", "âầẩẫấậ", "eèẻẽéẹ", "êềểễếệ", "iìỉĩíị", "oòỏõóọ", "ôồổỗốộ", "ơờởỡớợ", "uùủũúụ", "ưừửữứự", "yỳỷỹýỵ"};
    private static final String KEYS = "frxsj";

    private static boolean vowel(char c) { return "aăâeêioôơuưy".indexOf(c) >= 0; }
    private static char base(char c) { return switch (c) { case 'ă', 'â' -> 'a'; case 'ê' -> 'e'; case 'ô', 'ơ' -> 'o'; case 'ư' -> 'u'; default -> c; }; }
    private static boolean marked(char c) { return base(c) != c; }

    private static boolean rhyme(String r) {
        next: for (String x : RHYME) {
            if (x.length() < r.length()) continue;
            for (int i = 0; i < r.length(); i++) if (r.charAt(i) != x.charAt(i) && r.charAt(i) != base(x.charAt(i))) continue next;
            return true;
        }
        return false;
    }
    /** Âm tiết (có thể đang gõ dở) có hợp lệ không. */
    static boolean ok(CharSequence s, int tone) {
        String w = s.toString(); int v = 0; while (v < w.length() && !vowel(w.charAt(v))) v++;
        if (v == w.length()) { if (tone > 0) return false; if (w.isEmpty() || w.equals("q")) return true; for (String i : INIT) if (i.startsWith(w)) return true; return false; }
        if (tone > 0 && tone < 4 && (w.endsWith("c") || w.endsWith("p") || w.endsWith("t") || w.endsWith("ch"))) return false;
        if (w.startsWith("qu")) { String r = w.substring(2); return r.isEmpty() || rhyme(r) || rhyme("u" + r); }
        if (w.startsWith("gi")) { String r = w.substring(2); return r.isEmpty() || rhyme(r) || rhyme("i" + r); }
        if (v > 0) { boolean f = false; for (String i : INIT) if (i.equals(w.substring(0, v))) { f = true; break; } if (!f) return false; }
        return rhyme(w.substring(v));
    }
    private static int tonePos(CharSequence w) {
        int from = 0; String s = w.toString();
        if (s.startsWith("qu")) from = 2; else if (s.startsWith("gi") && s.length() > 2 && vowel(s.charAt(2))) from = 2;
        while (from < s.length() && !vowel(s.charAt(from))) from++;
        int to = from; while (to < s.length() && vowel(s.charAt(to))) to++;
        if (to == from) return -1;
        for (int i = to - 1; i >= from; i--) if (marked(s.charAt(i))) return i;
        int n = to - from; return n == 1 ? from : to < s.length() ? to - 1 : n == 2 ? from : from + 1;
    }
    static String spell(CharSequence w, int tone, CharSequence caps) {
        StringBuilder o = new StringBuilder(w); int p = tone > 0 ? tonePos(w) : -1;
        if (p >= 0) for (String t : TONED) if (t.charAt(0) == o.charAt(p)) { o.setCharAt(p, t.charAt(tone)); break; }
        if (caps != null) for (int i = 0; i < o.length(); i++) if (caps.charAt(i) == '1') o.setCharAt(i, Character.toUpperCase(o.charAt(i)));
        return o.toString();
    }

    static String convert(String raw) {
        StringBuilder w = new StringBuilder(), caps = new StringBuilder(); int tone = 0; boolean lock = false, wu = false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i), k = Character.toLowerCase(c); boolean undo = false;
            if (!lock) {
                int t = KEYS.indexOf(k) + 1; boolean live = ok(w, tone);   // từ đã hỏng (tiếng Anh) thì không gỡ dấu nữa
                if (t > 0 && tonePos(w) >= 0) { if (live && tone == t) { tone = 0; undo = true; } else if (ok(w, t)) { tone = t; continue; } }
                else if (k == 'z' && tone > 0) { tone = 0; continue; }
                else if (k == 'a' || k == 'e' || k == 'o') {
                    char h = k == 'a' ? 'â' : k == 'e' ? 'ê' : 'ô'; boolean done = false;
                    for (int p = w.length() - 1; p >= 0 && !undo; p--) {
                        if (live && w.charAt(p) == h) { w.setCharAt(p, k); undo = true; }
                        else if (w.charAt(p) == k) { w.setCharAt(p, h); if (ok(w, tone)) { done = true; break; } w.setCharAt(p, k); }
                    }
                    if (done) continue;
                } else if (k == 'w') {
                    if (horn(w, tone)) continue;
                    boolean had = false; for (int p = 0; p < w.length(); p++) if ("ăơư".indexOf(w.charAt(p)) >= 0) had = true;
                    if (had && live) { if (wu && w.charAt(w.length() - 1) == 'ư') { int p = w.indexOf("ư"); w.setCharAt(p, 'w'); lock = true; continue; } for (int p = 0; p < w.length(); p++) if ("ăơư".indexOf(w.charAt(p)) >= 0) w.setCharAt(p, base(w.charAt(p))); undo = true; }
                    else if (tonePos(w) < 0) { w.append('ư'); if (ok(w, tone)) { caps.append(c == k ? '0' : '1'); wu = true; continue; } w.setLength(w.length() - 1); }
                } else if (k == 'd' && w.length() > 0) {
                    if (live && w.charAt(0) == 'đ') { w.setCharAt(0, 'd'); undo = true; }
                    else if (w.charAt(0) == 'd') { w.setCharAt(0, 'đ'); if (ok(w, tone)) continue; w.setCharAt(0, 'd'); }
                }
            }
            int n = w.length();
            // "uơ" mà gõ tiếp thì thành "ươ": thuở, nhưng thương
            if (!lock && !undo && n > 1 && w.charAt(n - 1) == 'ơ' && w.charAt(n - 2) == 'u' && !(n > 2 && w.charAt(n - 3) == 'q')) w.setCharAt(n - 2, 'ư');
            w.append(k); caps.append(c == k ? '0' : '1'); lock |= undo;
        }
        return lock || ok(w, tone) ? spell(w, tone, caps) : raw;
    }
    private static boolean set(StringBuilder w, int p, char c, int tone) { char o = w.charAt(p); w.setCharAt(p, c); if (ok(w, tone)) return true; w.setCharAt(p, o); return false; }
    private static boolean horn(StringBuilder w, int tone) {
        int q = w.indexOf("q") == 0 ? 2 : 0, p = w.indexOf("uo", q);
        if (p >= 0) {
            if (p + 2 == w.length()) return set(w, p + 1, 'ơ', tone);
            w.setCharAt(p, 'ư'); if (set(w, p + 1, 'ơ', tone)) return true; w.setCharAt(p, 'u');
        }
        for (int i = q; i < w.length(); i++) { char c = w.charAt(i); if (c == 'u' && set(w, i, 'ư', tone) || c == 'o' && set(w, i, 'ơ', tone) || c == 'a' && set(w, i, 'ă', tone)) return true; }
        return false;
    }

    /** Phím cần gõ để ra chữ này. Dùng khi xoá lùi: bỏ chữ cuối rồi gõ tiếp vẫn đặt dấu đúng. */
    static String keys(String s) {
        StringBuilder o = new StringBuilder(); char tone = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i), k = Character.toLowerCase(c);
            for (String t : TONED) { int n = t.indexOf(k); if (n > 0) { tone = KEYS.charAt(n - 1); k = t.charAt(0); } }
            char m = switch (k) { case 'ă', 'ơ', 'ư' -> 'w'; case 'â' -> 'a'; case 'ê' -> 'e'; case 'ô' -> 'o'; case 'đ' -> 'd'; default -> 0; };
            char b = k == 'đ' ? 'd' : base(k); o.append(Character.isUpperCase(c) ? Character.toUpperCase(b) : b); if (m > 0) o.append(m);
        }
        if (tone > 0) o.append(tone); return o.toString();
    }
    private Telex() {}
}
