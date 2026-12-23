import AppKit
import ApplicationServices

/// Đọc cửa sổ chat WeChat qua Trợ năng: tên người, tin đang hiện, chữ trong ô soạn.
@MainActor
final class ChatReader {
    static let shared = ChatReader()
    static let bundle = "com.tencent.xinWeChat"
    struct Snapshot { var contact: String; var messages: [String]; var draft: String; var frame: NSRect }
    private var box: AXUIElement?, list: AXUIElement?, window: AXUIElement?, pid: pid_t = 0

    static var app: NSRunningApplication? { NSRunningApplication.runningApplications(withBundleIdentifier: bundle).first }

    private func get(_ e: AXUIElement, _ n: String) -> CFTypeRef? {
        var v: CFTypeRef?
        return AXUIElementCopyAttributeValue(e, n as CFString, &v) == .success ? v : nil
    }
    private func str(_ e: AXUIElement, _ n: String) -> String? { get(e, n) as? String }
    private func kids(_ e: AXUIElement) -> [AXUIElement] { get(e, kAXChildrenAttribute) as? [AXUIElement] ?? [] }

    /// Ô soạn và danh sách tin là hai anh em cùng cha.
    private func locate() -> Bool {
        box = nil; list = nil; window = nil
        guard let app = Self.app else { return false }
        pid = app.processIdentifier
        let root = AXUIElementCreateApplication(pid)
        AXUIElementSetMessagingTimeout(root, 0.4)
        var left = 500
        func walk(_ e: AXUIElement, _ d: Int) -> Bool {
            guard d < 14, left > 0 else { return false }
            let c = kids(e); left -= c.count
            let roles = c.map { str($0, kAXRoleAttribute) ?? "" }
            if let i = roles.firstIndex(of: kAXTextAreaRole), let j = roles.firstIndex(of: kAXListRole) { box = c[i]; list = c[j]; return true }
            for (x, r) in zip(c, roles) where r == kAXGroupRole || r == kAXSplitGroupRole { if walk(x, d + 1) { return true } }
            return false
        }
        for w in get(root, kAXWindowsAttribute) as? [AXUIElement] ?? [] where walk(w, 0) { window = w; return true }
        return false
    }

    func read() -> Snapshot? {
        if let b = box, Self.app?.processIdentifier == pid, str(b, kAXRoleAttribute) != nil {} else if !locate() { return nil }
        guard let box, let list, let window else { return nil }
        let name = str(box, kAXTitleAttribute) ?? ""
        guard !name.isEmpty else { self.box = nil; return nil }
        let rows = kids(list).suffix(80).compactMap { str($0, kAXTitleAttribute) }.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
        var r = CGRect.zero
        if let f = get(window, "AXFrame") { AXValueGetValue(f as! AXValue, .cgRect, &r) }
        let top = NSScreen.screens.first?.frame.maxY ?? 0
        return Snapshot(contact: name, messages: rows.filter(Self.isMessage), draft: (str(box, kAXValueAttribute) ?? "").trimmingCharacters(in: .whitespacesAndNewlines),
                        frame: NSRect(x: r.minX, y: top - r.maxY, width: r.width, height: r.height))
    }

    func focusBox() { if let box { AXUIElementSetAttributeValue(box, kAXFocusedAttribute as CFString, kCFBooleanTrue) } }

    /// Bỏ mốc giờ và nhãn ảnh, file.
    static func isMessage(_ s: String) -> Bool {
        guard s.contains(where: \.isLetter) else { return false }
        let day = #"(mon|tues|wednes|thurs|fri|satur|sun)day|(mon|tue|wed|thu|fri|sat|sun)|today|yesterday|hôm nay|hôm qua|thứ \S+|chủ nhật|(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*|[\d/.,-]+|am|pm"#
        if s.count < 40, s.range(of: "^((\(day)),? ?)*\\d{1,2}:\\d{2}( ?[ap]m)?$", options: [.regularExpression, .caseInsensitive]) != nil { return false }
        if s.range(of: #"^\[?(photo|image|sticker|video|voice|file|animated sticker)s?\]?$"#, options: [.regularExpression, .caseInsensitive]) != nil { return false }
        return true
    }
}
