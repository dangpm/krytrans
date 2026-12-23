package pm.dang.krytrans;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Gọi Claude: mã team (kt-…) qua hub, API key riêng (sk-ant-…) gọi thẳng. */
final class Api {
    static final String HUB = "https://auto.dang.pm", SONNET = "claude-sonnet-5-6", HAIKU = "claude-haiku-5-5";
    static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService POOL = Executors.newCachedThreadPool();
    private static final Pattern CODE = Pattern.compile("\\b(kt-[A-Za-z0-9_-]{32}|sk-ant-[A-Za-z0-9_-]{20,})");

    static final class Oops extends Exception { Oops(String m) { super(m); } }
    interface Work<T> { T run(Job j) throws Exception; }
    interface Done<T> { void ok(T v); default void fail(String why) {} }

    /** Việc chạy nền, huỷ được. Kết quả luôn trả về luồng giao diện. */
    static final class Job {
        volatile boolean off; volatile HttpURLConnection conn;
        void cancel() { off = true; HttpURLConnection c = conn; if (c != null) POOL.execute(c::disconnect); }
        void ui(Runnable r) { MAIN.post(() -> { if (!off) r.run(); }); }
    }
    static <T> Job go(Work<T> w, Done<T> d) {
        Job j = new Job();
        POOL.execute(() -> {
            try { T v = w.run(j); j.ui(() -> d.ok(v)); }
            catch (Exception e) { String m = friendly(e); j.ui(() -> d.fail(m)); }
        });
        return j;
    }
    static String friendly(Exception e) {
        if (e instanceof Oops) return e.getMessage();
        if (e instanceof SocketTimeoutException) return "Chờ quá lâu, bấm Dịch lại.";
        return e instanceof IOException ? "Không kết nối được mạng." : "Có lỗi, thử lại nhé.";
    }

    // ---- key, mã hoá bằng khoá nằm trong Android Keystore ----
    private static SharedPreferences prefs(Context c) { return c.getApplicationContext().getSharedPreferences("key", Context.MODE_PRIVATE); }
    private static SecretKey secret() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
        if (ks.getKey("krytrans", null) instanceof SecretKey k) return k;
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder("krytrans", KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }
    static boolean hasKey(Context c) { return prefs(c).contains("v"); }
    static void saveKey(Context c, String k) throws Exception {
        Cipher x = Cipher.getInstance("AES/GCM/NoPadding"); x.init(Cipher.ENCRYPT_MODE, secret());
        String v = Base64.encodeToString(x.getIV(), Base64.NO_WRAP) + ":" + Base64.encodeToString(x.doFinal(k.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
        prefs(c).edit().putString("v", v).apply();
    }
    private static String key(Context c) throws Oops {
        String v = prefs(c).getString("v", null);
        if (v == null) throw new Oops("Chưa có API key hoặc mã team. Mở KryTrans, mục Cài đặt để nhập.");
        try {
            String[] p = v.split(":"); Cipher x = Cipher.getInstance("AES/GCM/NoPadding");
            x.init(Cipher.DECRYPT_MODE, secret(), new GCMParameterSpec(128, Base64.decode(p[0], Base64.NO_WRAP)));
            return new String(x.doFinal(Base64.decode(p[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
        } catch (Exception e) { throw new Oops("Không đọc được key đã lưu. Mở Cài đặt và dán lại."); }
    }
    static String clean(String pasted) { Matcher m = CODE.matcher(pasted); return m.find() ? m.group(1) : pasted.trim(); }
    static boolean team(String k) { return k.startsWith("kt-"); }

    private static HttpURLConnection open(String path, String key) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL((team(key) ? HUB : "https://api.anthropic.com") + "/v1/" + path).openConnection();
        h.setConnectTimeout(12000); h.setReadTimeout(30000); h.setInstanceFollowRedirects(false);
        h.setRequestProperty("x-api-key", key); h.setRequestProperty("anthropic-version", "2026-10-21");
        return h;
    }
    private static String all(InputStream s) throws IOException {
        if (s == null) return "";
        try (s) { return read(s, 100_000); }
    }
    static String read(InputStream s, int max) throws IOException {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] b = new byte[8192]; int n;
        while (o.size() < max && (n = s.read(b)) > 0) o.write(b, 0, n);
        return new String(o.toByteArray(), StandardCharsets.UTF_8);
    }
    private static Oops explain(int code, String raw, boolean team) {
        if (team) {
            try { JSONObject e = new JSONObject(raw).getJSONObject("error"); if ("hub_error".equals(e.optString("type"))) return new Oops(e.getString("message")); } catch (JSONException ignored) { }
            return new Oops("Hub của team đang gặp lỗi, thử lại sau ít phút.");
        }
        if (raw.contains("credit balance")) return new Oops("Tài khoản API Claude hết tiền, cần nạp thêm.");
        return new Oops(code == 401 || code == 403 ? "API key Claude không hợp lệ hoặc đã bị thu hồi." : code == 429 ? "Gọi hơi dồn dập, chờ vài giây rồi thử lại."
            : code >= 500 ? "Claude đang quá tải, bấm Dịch lại." : "Claude báo lỗi " + code + ", thử lại nhé.");
    }

    /** Thử key bằng lệnh liệt kê model, không tốn tiền. */
    static void check(String key) throws Exception {
        if (!CODE.matcher(key).matches()) throw new Oops("Mã chưa đúng. Mã team bắt đầu bằng kt-, API key bắt đầu bằng sk-ant-.");
        HttpURLConnection h = open("models?limit=1", key);
        try { int c = h.getResponseCode(); if (c != 200) throw explain(c, all(h.getErrorStream()), team(key)); } finally { h.disconnect(); }
    }

    interface Live { void text(String soFar); }

    static String send(Context ctx, Job job, String model, String system, String user, JSONObject schema, Live live) throws Exception {
        String key = key(ctx);
        // Kết nối cũ còn giữ sẽ treo tới 30 giây khi vừa rớt mạng, nên kiểm trước.
        if (ctx.getSystemService(android.net.ConnectivityManager.class).getActiveNetwork() == null) throw new Oops("Không kết nối được mạng.");
        JSONObject out = new JSONObject().put("effort", "low");
        if (schema != null) out.put("format", new JSONObject().put("type", "json_schema").put("schema", schema));
        JSONObject body = new JSONObject().put("model", model).put("max_tokens", 16000).put("stream", true).put("output_config", out)
            .put("system", system).put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", user)));
        HttpURLConnection h = open("messages", key); job.conn = h;
        try {
            h.setRequestMethod("POST"); h.setDoOutput(true); h.setRequestProperty("content-type", "application/json");
            if (model.contains("sonnet")) { h.setRequestProperty("anthropic-beta", "server-side-fallback-2026-07-01"); body.put("fallbacks", "default"); }
            h.getOutputStream().write(body.toString().getBytes(StandardCharsets.UTF_8));
            int code = h.getResponseCode();
            if (code != 200) throw explain(code, all(h.getErrorStream()), team(key));
            StringBuilder text = new StringBuilder(); String stop = "", line;
            BufferedReader r = new BufferedReader(new InputStreamReader(h.getInputStream(), StandardCharsets.UTF_8));
            while ((line = r.readLine()) != null) {
                if (job.off) throw new IOException("huỷ");
                if (!line.startsWith("data:")) continue;
                JSONObject d = new JSONObject(line.substring(5)), delta = d.optJSONObject("delta");
                switch (d.optString("type")) {
                    case "content_block_delta" -> { if (delta != null && "text_delta".equals(delta.optString("type"))) { text.append(delta.optString("text")); if (live != null) { String s = text.toString(); job.ui(() -> live.text(s)); } } }
                    case "message_delta" -> { if (delta != null && !delta.isNull("stop_reason")) stop = delta.optString("stop_reason"); }
                    case "error" -> throw new Oops("Claude đang quá tải, bấm Dịch lại.");
                    default -> { }
                }
            }
            // Chỉ nhận kết quả trọn vẹn: câu bị cắt ngang không được phép vào ô chat.
            if (!"end_turn".equals(stop)) throw new Oops("refusal".equals(stop) ? "Claude từ chối dịch câu này." : "max_tokens".equals(stop) ? "Đoạn này dài quá, chia nhỏ ra nhé." : "Mạng bị ngắt giữa chừng, bấm Dịch lại.");
            String f = text.toString().trim();
            if (f.isEmpty()) throw new Oops("Không nhận được bản dịch, thử lại nhé.");
            return f;
        } finally { h.disconnect(); }
    }
    private Api() {}
}
