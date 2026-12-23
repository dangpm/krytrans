import AppKit
import ApplicationServices
import Carbon.HIToolbox

/// Lấy và thay chữ trong app đang mở. Luôn trả lại clipboard cũ của người dùng.
@MainActor
enum TextBridge {
    static var trusted: Bool { AXIsProcessTrusted() }
    static let transient = NSPasteboard.PasteboardType("org.nspasteboard.TransientType")
    static let concealed = NSPasteboard.PasteboardType("org.nspasteboard.ConcealedType")

    static func askPermission() {
        _ = AXIsProcessTrustedWithOptions([kAXTrustedCheckOptionPrompt.takeUnretainedValue() as String: true] as CFDictionary)
    }

    private static func pause(_ ms: Int) async { try? await Task.sleep(for: .milliseconds(ms)) }

    private static func key(_ code: Int) {
        let src = CGEventSource(stateID: .privateState)
        for down in [true, false] {
            let e = CGEvent(keyboardEventSource: src, virtualKey: CGKeyCode(code), keyDown: down)
            e?.flags = .maskCommand
            e?.post(tap: .cghidEventTap)
        }
    }

    /// Chờ người dùng nhả ⌥ để phím giả lập không bị lẫn.
    private static func waitModifiers() async {
        for _ in 0..<40 {
            let f = CGEventSource.flagsState(.hidSystemState)
            if f.isDisjoint(with: [.maskAlternate, .maskCommand, .maskControl, .maskShift]) { return }
            await pause(10)
        }
    }

    private static func snapshot() -> [NSPasteboardItem] {
        (NSPasteboard.general.pasteboardItems ?? []).map { old in
            let n = NSPasteboardItem()
            for t in old.types { if let d = old.data(forType: t) { n.setData(d, forType: t) } }
            return n
        }
    }

    private static func restore(_ items: [NSPasteboardItem]) {
        let pb = NSPasteboard.general
        pb.clearContents()
        if !items.isEmpty { pb.writeObjects(items) }
    }

    static func focused() -> AXUIElement? {
        var v: CFTypeRef?
        guard AXUIElementCopyAttributeValue(AXUIElementCreateSystemWide(), kAXFocusedUIElementAttribute as CFString, &v) == .success,
              let v, CFGetTypeID(v) == AXUIElementGetTypeID() else { return nil }
        return (v as! AXUIElement)
    }

    private static func attr(_ e: AXUIElement, _ name: String) -> String? {
        var v: CFTypeRef?
        return AXUIElementCopyAttributeValue(e, name as CFString, &v) == .success ? v as? String : nil
    }

    private static func clean(_ s: String?) -> String? {
        guard let t = s?.trimmingCharacters(in: .whitespacesAndNewlines), !t.isEmpty else { return nil }
        return t
    }

    private static func copy() async -> String? {
        let pb = NSPasteboard.general, saved = snapshot(), before = pb.changeCount
        key(kVK_ANSI_C)
        for _ in 0..<35 {
            await pause(10)
            guard pb.changeCount != before else { continue }
            await pause(15)
            let t = pb.string(forType: .string)
            restore(saved)
            return clean(t)
        }
        return nil
    }

    static func selection() async -> String? {
        guard trusted, !IsSecureEventInputEnabled() else { return nil }
        await waitModifiers()
        if let f = focused(), let t = clean(attr(f, kAXSelectedTextAttribute)) { return t }
        return await copy()
    }

    enum Draft { case text(String, whole: Bool), empty, tooLong, notTextBox }

    /// Chữ sắp gửi: ưu tiên phần bôi đen, không có thì lấy cả ô chat.
    static func draft() async -> Draft {
        if let t = await selection() { return .text(t, whole: false) }
        let blocked = [kAXListRole, kAXTableRole, kAXOutlineRole, kAXButtonRole, kAXBrowserRole, kAXImageRole]
        if NSWorkspace.shared.frontmostApplication?.bundleIdentifier == "com.apple.finder" { return .notTextBox }
        if let f = focused(), let r = attr(f, kAXRoleAttribute), blocked.contains(r) { return .notTextBox }
        key(kVK_ANSI_A)
        await pause(60)
        guard let t = await copy() else { return .empty }
        // Cả một tài liệu dài thì không tự thay.
        return t.count > 1500 ? .tooLong : .text(t, whole: true)
    }

    static func paste(_ text: String, selectAll: Bool) async {
        let pb = NSPasteboard.general, saved = snapshot()
        if selectAll { key(kVK_ANSI_A); await pause(60) }
        let item = NSPasteboardItem()
        item.setString(text, forType: .string)
        item.setString("", forType: transient)
        item.setString("", forType: concealed)
        pb.clearContents(); pb.writeObjects([item])
        let mine = pb.changeCount
        await pause(20)
        key(kVK_ANSI_V)
        await pause(450)
        if pb.changeCount == mine { restore(saved) }
    }

    /// Khung của ô đang gõ hoặc cửa sổ trước mặt, theo toạ độ AppKit.
    static func anchor(pid: pid_t) -> NSRect? {
        let top = NSScreen.screens.first?.frame.maxY ?? 0
        let list = CGWindowListCopyWindowInfo([.optionOnScreenOnly, .excludeDesktopElements], kCGNullWindowID) as? [[String: Any]] ?? []
        for w in list where w[kCGWindowOwnerPID as String] as? pid_t == pid && w[kCGWindowLayer as String] as? Int == 0 {
            guard let b = w[kCGWindowBounds as String] as? NSDictionary,
                  let r = CGRect(dictionaryRepresentation: b as CFDictionary), r.width > 200, r.height > 150 else { continue }
            return NSRect(x: r.minX, y: top - r.maxY, width: r.width, height: r.height)
        }
        return nil
    }
}

@MainActor
final class HotKeys {
    static let shared = HotKeys()
    private var refs: [UInt32: EventHotKeyRef] = [:]
    private var actions: [UInt32: () -> Void] = [:]
    static let letters: [String: Int] = ["C": kVK_ANSI_C, "G": kVK_ANSI_G, "D": kVK_ANSI_D, "E": kVK_ANSI_E, "T": kVK_ANSI_T, "R": kVK_ANSI_R, "S": kVK_ANSI_S, "W": kVK_ANSI_W]

    private init() {
        var spec = EventTypeSpec(eventClass: OSType(kEventClassKeyboard), eventKind: UInt32(kEventHotKeyPressed))
        InstallEventHandler(GetApplicationEventTarget(), { _, ev, _ in
            var id = EventHotKeyID()
            GetEventParameter(ev, EventParamName(kEventParamDirectObject), EventParamType(typeEventHotKeyID), nil,
                              MemoryLayout<EventHotKeyID>.size, nil, &id)
            let n = id.id
            MainActor.assumeIsolated { HotKeys.shared.actions[n]?() }
            return noErr
        }, 1, &spec, nil, nil)
    }

    @discardableResult
    func set(_ id: UInt32, code: Int, mods: Int, _ action: @escaping () -> Void) -> Bool {
        clear(id)
        var ref: EventHotKeyRef?
        let st = RegisterEventHotKey(UInt32(code), UInt32(mods), EventHotKeyID(signature: 0x5154_5231, id: id), GetApplicationEventTarget(), 0, &ref)
        guard st == noErr, let ref else { return false }
        refs[id] = ref; actions[id] = action
        return true
    }

    @discardableResult
    func set(_ id: UInt32, _ name: String, _ action: @escaping () -> Void) -> Bool {
        var mods = 0
        if name.contains("⌥") { mods |= optionKey }
        if name.contains("⌘") { mods |= cmdKey }
        if name.contains("⌃") { mods |= controlKey }
        guard let l = name.last, let code = Self.letters[String(l)] else { return false }
        return set(id, code: code, mods: mods, action)
    }

    func clear(_ id: UInt32) {
        if let r = refs.removeValue(forKey: id) { UnregisterEventHotKey(r) }
        actions[id] = nil
    }
}
