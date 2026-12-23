import Foundation
import Security

struct TranslateError: LocalizedError { let errorDescription: String? }

/// Key của từng người nằm trong Keychain của máy họ.
enum KeyStore {
    private static let base: [String: Any] = [kSecClass as String: kSecClassGenericPassword,
        kSecAttrService as String: "pm.dang.krytrans", kSecAttrAccount as String: "anthropic-api-key"]

    static func read() -> String? {
        var q = base; q[kSecReturnData as String] = true
        var r: CFTypeRef?
        guard SecItemCopyMatching(q as CFDictionary, &r) == errSecSuccess, let d = r as? Data else { return nil }
        return String(data: d, encoding: .utf8)
    }
    static func save(_ k: String) -> Bool {
        SecItemDelete(base as CFDictionary)
        guard !k.isEmpty else { return true }
        var q = base; q[kSecValueData as String] = Data(k.utf8)
        q[kSecAttrAccessible as String] = kSecAttrAccessibleWhenUnlockedThisDeviceOnly
        return SecItemAdd(q as CFDictionary, nil) == errSecSuccess
    }
}

@MainActor
enum Claude {
    private static var cached: (key: String, workspace: String?)?

    /// Mã team (kt-…) đi qua hub của người quản lý. API key riêng (sk-ant-…) gọi thẳng Claude.
    static let hub = "https://auto.dang.pm"
    static func isTeam(_ key: String) -> Bool { key.hasPrefix("kt-") }
    private static func base(_ key: String?) -> String { key.map(isTeam) == true ? hub : "https://api.anthropic.com" }

    /// Dán nguyên lời nhắn của người quản lý cũng được: chỉ lấy phần mã.
    static func clean(_ pasted: String) -> String {
        if let r = pasted.range(of: #"\b(kt-[A-Za-z0-9_-]{32}|sk-ant-[A-Za-z0-9_-]{20,})"#, options: .regularExpression) { return String(pasted[r]) }
        return pasted.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    static func credentials(refresh: Bool = false) -> (key: String, workspace: String?)? {
        if !refresh, let c = cached { return c }
        if let k = ProcessInfo.processInfo.environment["QT_KEY"], !k.isEmpty { cached = (k, nil); return cached }   // chỉ để chạy bộ kiểm
        if let k = KeyStore.read(), !k.isEmpty { cached = (k, nil); return cached }
        // Máy có sẵn file env chung thì dùng luôn, không chép key đi đâu.
        let url = FileManager.default.homeDirectoryForCurrentUser.appendingPathComponent(".config/anthropic-api.env")
        guard let s = try? String(contentsOf: url, encoding: .utf8) else { cached = nil; return nil }
        var env: [String: String] = [:]
        for var line in s.split(separator: "\n").map({ $0.trimmingCharacters(in: .whitespaces) }) {
            if line.hasPrefix("export ") { line.removeFirst(7) }
            guard !line.hasPrefix("#"), let i = line.firstIndex(of: "=") else { continue }
            env[String(line[..<i])] = line[line.index(after: i)...].trimmingCharacters(in: CharacterSet(charactersIn: "\"' "))
        }
        guard let k = env["ANTHROPIC_API_KEY"], !k.isEmpty else { cached = nil; return nil }
        cached = (k, env["ANTHROPIC_WORKSPACE_ID"].flatMap { $0.isEmpty ? nil : $0 })
        return cached
    }

    private static func request(_ path: String, _ cred: (key: String, workspace: String?)) -> URLRequest {
        var r = URLRequest(url: URL(string: "\(base(cred.key))/v1/\(path)")!, timeoutInterval: 30)
        r.setValue(cred.key, forHTTPHeaderField: "x-api-key")
        if let w = cred.workspace { r.setValue(w, forHTTPHeaderField: "anthropic-workspace-id") }
        r.setValue("2026-10-21", forHTTPHeaderField: "anthropic-version")
        return r
    }

    /// Thử key bằng lệnh liệt kê model (không tốn tiền). nil = dùng được.
    static func check(_ key: String) async -> String? {
        do {
            let (d, resp) = try await URLSession.shared.data(for: request("models?limit=1", (key, nil)))
            let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
            return code == 200 ? nil : explain(code, String(decoding: d, as: UTF8.self), team: isTeam(key))
        } catch { return friendly(error) }
    }

    static func send(model: String, system: String, user: String, schema: [String: Any]? = nil,
                     onUpdate: (@MainActor (String) -> Void)? = nil) async throws -> String {
        guard let cred = credentials() else { throw TranslateError(errorDescription: "Chưa có API key hoặc mã team. Mở Cài đặt, mục Chung để nhập.") }
        var out: [String: Any] = ["effort": "low"]
        if let schema { out["format"] = ["type": "json_schema", "schema": schema] }
        var body: [String: Any] = ["model": model, "max_tokens": 16000, "stream": true, "output_config": out,
                                   "system": system, "messages": [["role": "user", "content": user]]]
        var req = request("messages", cred)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "content-type")
        if model.contains("sonnet") {
            req.setValue("server-side-fallback-2026-07-01", forHTTPHeaderField: "anthropic-beta")
            body["fallbacks"] = "default"
        }
        req.httpBody = try JSONSerialization.data(withJSONObject: body)

        let (bytes, resp) = try await URLSession.shared.bytes(for: req)
        let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
        guard code == 200 else {
            var raw = ""
            for try await l in bytes.lines { raw += l }
            throw TranslateError(errorDescription: explain(code, raw, team: isTeam(cred.key)))
        }
        var text = "", stop: String?
        for try await line in bytes.lines where line.hasPrefix("data:") {
            guard let d = try? JSONSerialization.jsonObject(with: Data(line.dropFirst(5).utf8)) as? [String: Any] else { continue }
            let delta = d["delta"] as? [String: Any]
            switch d["type"] as? String {
            case "content_block_delta":
                if delta?["type"] as? String == "text_delta", let t = delta?["text"] as? String { text += t; onUpdate?(text) }
            case "message_delta": if let s = delta?["stop_reason"] as? String { stop = s }
            case "error": throw TranslateError(errorDescription: "Claude đang quá tải, bấm Dịch lại.")
            default: break
            }
        }
        try Task.checkCancellation()
        // Chỉ nhận kết quả trọn vẹn: câu bị cắt ngang không được phép vào ô chat.
        guard stop == "end_turn" else {
            throw TranslateError(errorDescription: stop == "refusal" ? "Claude từ chối dịch câu này."
                : stop == "max_tokens" ? "Đoạn này dài quá, chia nhỏ ra nhé." : "Mạng bị ngắt giữa chừng, bấm Dịch lại.")
        }
        let final = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !final.isEmpty else { throw TranslateError(errorDescription: "Không nhận được bản dịch, thử lại nhé.") }
        return final
    }

    private static func explain(_ code: Int, _ raw: String, team: Bool) -> String {
        if team {   // hub trả sẵn câu tiếng Việt: mã sai, bị khoá, hết hạn mức…
            let e = (try? JSONSerialization.jsonObject(with: Data(raw.utf8)) as? [String: Any])?["error"] as? [String: Any]
            if e?["type"] as? String == "hub_error", let m = e?["message"] as? String { return m }
            return "Hub của team đang gặp lỗi, thử lại sau ít phút."
        }
        if raw.contains("credit balance") { return "Tài khoản API Claude hết tiền, cần nạp thêm." }
        switch code {
        case 401, 403: return "API key Claude không hợp lệ hoặc đã bị thu hồi."
        case 429: return "Gọi hơi dồn dập, chờ vài giây rồi thử lại."
        case 500...: return "Claude đang quá tải, bấm Dịch lại."
        default: return "Lỗi \(code): \(raw.prefix(160))"
        }
    }

    static func friendly(_ e: Error) -> String {
        if let u = e as? URLError { return u.code == .timedOut ? "Chờ quá lâu, bấm Dịch lại." : "Không kết nối được mạng." }
        return e.localizedDescription
    }

    static func isCancel(_ e: Error) -> Bool { e is CancellationError || (e as? URLError)?.code == .cancelled }

    /// Mở sẵn kết nối để câu đầu tiên không phải chờ bắt tay TLS.
    static func prewarm() {
        var r = URLRequest(url: URL(string: base(credentials()?.key))!); r.httpMethod = "HEAD"
        URLSession.shared.dataTask(with: r).resume()
    }
}
