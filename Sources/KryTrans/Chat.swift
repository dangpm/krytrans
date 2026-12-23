import AppKit
import SwiftUI

/// Khung chat qua lại: soi các tin đang hiện trong WeChat, dịch tin mới, và đưa câu trả lời vào ô chat.
@MainActor
final class Chat: ObservableObject {
    static let shared = Chat()
    struct Row: Identifiable, Equatable { let id: String; let text: String }
    enum Step: Equatable { case idle, translating, blocked, ready, sent, failed(String) }

    @Published var contact = ""
    @Published var rows: [Row] = []
    @Published var vi: [String: String] = [:]          // bản dịch theo câu gốc, chỉ nằm trong RAM
    @Published var errors: [String: String] = [:]
    @Published var mine: [String: String] = [:]        // câu tiếng Anh app đã soạn → câu tiếng Việt của bạn
    @Published var opened: String?
    @Published var input = ""
    @Published var source = ""
    @Published var english = ""
    @Published var back = ""
    @Published var step = Step.idle
    @Published var note = ""
    @Published var found = true
    @Published var noteOpen = false
    @Published var focusTick = 0
    let teach = Teach(), replyTeach = Teach()
    private(set) var isOpen = false
    let panel = ChatPanel()

    private var timer: Timer?
    private var busy: Set<String> = []
    private var pending: [String] = []
    private var job: Task<Void, Never>?
    private var backJob: Task<Void, Never>?
    private var inserted: String?
    private let reader = ChatReader.shared

    private static func flat(_ s: String) -> String { s.split(whereSeparator: \.isWhitespace).joined(separator: " ") }

    // MARK: mở, đóng

    func toggle() {
        if isOpen, panel.isVisible, panel.isKeyWindow { return close() }
        open()
    }

    func open(focus: Bool = true) {
        guard TextBridge.trusted else { TextBridge.askPermission(); return }
        guard let wx = ChatReader.app else {
            let a = NSAlert(); a.messageText = "WeChat chưa mở"; a.informativeText = "Mở WeChat, chọn một cuộc chat rồi bấm lại."; NSApp.activate(); a.runModal(); return
        }
        isOpen = true
        if focus, NSWorkspace.shared.frontmostApplication?.processIdentifier != wx.processIdentifier { wx.activate() }
        if timer == nil { timer = Timer.scheduledTimer(withTimeInterval: 0.7, repeats: true) { _ in MainActor.assumeIsolated { Chat.shared.tick() } } }
        tick(force: true)
        if focus { panel.makeKeyAndOrderFront(nil); focusTick += 1 }
    }

    func close() { isOpen = false; timer?.invalidate(); timer = nil; panel.orderOut(nil) }

    private func tick(force: Bool = false) {
        guard isOpen else { return }
        guard force || NSWorkspace.shared.frontmostApplication?.bundleIdentifier == ChatReader.bundle else { panel.orderOut(nil); return }
        guard let s = reader.read() else { found = false; if force { panel.show(self, beside: nil) }; return }
        found = true
        panel.show(self, beside: s.frame)
        if s.contact != contact { switchTo(s.contact) }

        var count: [String: Int] = [:]
        let now = s.messages.map { t -> Row in count[t, default: 0] += 1; return Row(id: "\(count[t]!)|\(t)", text: t) }
        // Chỉ dịch khi màn hình đứng yên qua hai nhịp, để lúc cuộn nhanh không dịch thừa.
        if now == rows { translateMissing() } else { rows = now }

        if let i = inserted, step == .ready, s.draft.isEmpty, s.messages.suffix(3).contains(where: { Self.flat($0) == Self.flat(i) }) {
            step = .sent; inserted = nil; note = ""
            panel.makeKeyAndOrderFront(nil); focusTick += 1
        }
    }

    private func switchTo(_ c: String) {
        job?.cancel(); backJob?.cancel(); teach.reset(); replyTeach.reset()
        contact = c; rows = []; opened = nil; input = ""; source = ""; english = ""; back = ""; step = .idle; note = ""; inserted = nil; noteOpen = false
        pending = []
    }

    // MARK: tin nhận

    func original(_ t: String) -> String? { mine[Self.flat(t)] }

    private func translateMissing() {
        for (i, r) in rows.enumerated() where vi[r.text] == nil && errors[r.text] == nil && !busy.contains(r.text) && busy.count < 3 {
            if original(r.text) != nil { continue }
            if Translator.isVietnamese(r.text) { vi[r.text] = r.text; continue }
            fetch(r.text, before: rows[max(0, i - 5)..<i].map(\.text))
        }
    }

    private func fetch(_ t: String, before: [String], extra: String? = nil) {
        busy.insert(t); errors[t] = nil
        let who = contact
        Task {
            defer { busy.remove(t) }
            do {
                let r = try await Translator.translate(t, to: .vi, key: who, contact: who, before: before, extra: extra)
                vi[t] = r; Memory.shared.remember(source: t, target: r, key: who)
            } catch { errors[t] = Claude.friendly(error) }
        }
    }

    func retry(_ t: String) { errors[t] = nil; fetch(t, before: []) }

    func openRow(_ r: Row) { teach.reset(); opened = opened == r.id ? nil : r.id }

    func feedback(on t: String) {
        let why = teach.take(); guard !why.isEmpty, let bad = vi[t] else { return }
        teach.learn(source: t, bad: bad, reason: why, contact: contact)
        vi[t] = nil; fetch(t, before: [], extra: Translator.revise(bad, why))
    }

    // MARK: trả lời

    func submit() {
        let t = input.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !t.isEmpty else { return }
        source = t; replyTeach.reset(); compose(extra: nil)
    }

    /// Phím ⌥E khi khung đang mở: lấy câu bạn gõ thẳng trong ô chat WeChat.
    func submitFromBox() {
        guard let s = reader.read(), s.contact == contact, !s.draft.isEmpty else { panel.makeKeyAndOrderFront(nil); focusTick += 1; return }
        source = s.draft; inserted = s.draft; replyTeach.reset(); compose(extra: nil)
    }

    private func compose(extra: String?) {
        job?.cancel(); backJob?.cancel()
        let who = contact, src = source, before = rows.suffix(6).map(\.text)
        step = .translating; english = ""; back = ""; note = ""
        job = Task {
            do {
                let r = try await Translator.translate(src, to: .en, key: who, contact: who, before: before, extra: extra) { [weak self] s in if !Task.isCancelled { self?.english = s } }
                guard !Task.isCancelled, who == contact else { return }
                english = r; checkBack(r)
                Memory.shared.remember(source: src, target: r, key: who)
                if input.trimmingCharacters(in: .whitespacesAndNewlines) == src { input = "" }
                await insert(force: false)
            } catch { if !Task.isCancelled, !Claude.isCancel(error) { step = .failed(Claude.friendly(error)) } }
        }
    }

    private func checkBack(_ en: String) {
        backJob = Task { let r = await Translator.back(en); if !Task.isCancelled { back = r ?? "Chưa dịch ngược được." } }
    }

    func replaceAnyway() { job?.cancel(); job = Task { await insert(force: true) } }

    private func insert(force: Bool) async {
        let text = english, who = contact
        guard let wx = ChatReader.app, let s = reader.read(), s.contact == who else {
            step = .failed("Bạn đã chuyển sang cuộc chat khác nên tôi chưa đưa câu này vào."); return
        }
        guard force || s.draft.isEmpty || Self.flat(s.draft) == inserted.map(Self.flat) else { step = .blocked; return }
        guard force || NSWorkspace.shared.frontmostApplication?.processIdentifier == wx.processIdentifier else {
            step = .blocked; return
        }
        panel.yieldFocus(); wx.activate(); reader.focusBox()
        try? await Task.sleep(for: .milliseconds(120))
        guard !Task.isCancelled, NSWorkspace.shared.frontmostApplication?.processIdentifier == wx.processIdentifier,
              reader.read()?.contact == who else { step = .blocked; return }
        await TextBridge.paste(text, selectAll: true)
        guard !Task.isCancelled else { return }
        if let d = reader.read()?.draft, Self.flat(d) == Self.flat(text) {
            inserted = text; mine[Self.flat(text)] = source; step = .ready
        } else { step = .failed("Chưa đưa được vào ô chat. Bấm Sao chép rồi dán.") }
    }

    func feedbackOnReply() {
        let why = replyTeach.take(); guard !why.isEmpty, !english.isEmpty else { return }
        replyTeach.learn(source: source, bad: english, reason: why, contact: contact)
        compose(extra: Translator.revise(english, why))
    }
    func approve() { Memory.shared.learn(source: source, target: english); note = "Đã nhớ cách viết này." }
    func editAgain() { input = source; focusTick += 1; panel.makeKeyAndOrderFront(nil) }
    func copy() { NSPasteboard.general.clearContents(); NSPasteboard.general.setString(english, forType: .string); note = "Đã chép." }

    func demo() {
        contact = "Sam (nhà cung cấp)"
        let a = "Morning! Quick heads up, the courier is running behind so the signage won't land until Thursday."
        let b = "Can you sort out someone to be on site around 2pm to sign for it?"
        let m = "Sure, I'll be there at 2. Could you send me the tracking number?"
        rows = [a, m, b].enumerated().map { Row(id: "\($0.offset)", text: $0.element) }
        vi = [a: "Chào buổi sáng! Báo nhanh là bên giao hàng đang bị trễ nên bảng hiệu tới thứ Năm mới có nha.",
              b: "Bạn sắp xếp được ai có mặt tại chỗ tầm 2 giờ chiều để ký nhận không?"]
        mine = [Self.flat(m): "Được, 2 giờ mình có mặt. Bạn gửi mình mã vận đơn nhé?"]
        opened = "0"
        teach.phrases = [Phrase(term: "heads up", meaning: "lời báo trước", example: "", example_vi: ""), Phrase(term: "run behind", meaning: "bị trễ so với kế hoạch", example: "", example_vi: "")]
        source = "để mình hỏi bên quán rồi báo lại trong chiều nay nha"
        english = "Let me check with the restaurant and get back to you this afternoon."
        back = "Để tôi hỏi bên nhà hàng rồi báo lại bạn chiều nay."; step = .ready
    }
}

@MainActor
final class ChatPanel: NSPanel {
    static let width: CGFloat = 400
    private var last: NSRect?
    init() {
        super.init(contentRect: NSRect(x: 0, y: 0, width: Self.width, height: 640), styleMask: [.borderless, .nonactivatingPanel], backing: .buffered, defer: true)
        isFloatingPanel = true; level = .floating; hidesOnDeactivate = false; becomesKeyOnlyIfNeeded = true
        collectionBehavior = [.fullScreenAuxiliary, .moveToActiveSpace]
        backgroundColor = .clear; isOpaque = false; hasShadow = true; isMovableByWindowBackground = true
        isReleasedWhenClosed = false; animationBehavior = .none
    }
    override var canBecomeKey: Bool { true }
    override func cancelOperation(_ sender: Any?) { Chat.shared.close() }

    func show(_ c: Chat, beside w: NSRect?) {
        if contentView is NSHostingView<ChatView> == false { let h = NSHostingView(rootView: ChatView(c: c, teach: c.teach, replyTeach: c.replyTeach)); h.sizingOptions = []; contentView = h }
        // Chỉ bám lại khi cửa sổ WeChat đổi chỗ, để bạn kéo khung đi đâu thì nó ở đó.
        if let w, w != last {
            last = w
            let s = (NSScreen.screens.first { $0.frame.contains(NSPoint(x: w.midX, y: w.midY)) } ?? NSScreen.main)?.visibleFrame ?? .zero
            let right = s.maxX - w.maxX >= w.minX - s.minX
            let x = min(max(right ? w.maxX + 10 : w.minX - Self.width - 10, s.minX + 6), s.maxX - Self.width - 6)
            let h = min(max(w.height, 480), s.height - 12)
            setFrame(NSRect(x: x, y: min(max(w.maxY - h, s.minY + 6), s.maxY - h - 6), width: Self.width, height: h), display: true)
        }
        if !isVisible { orderFrontRegardless() }
    }
    func yieldFocus() { if isKeyWindow { orderOut(nil); orderFrontRegardless() } }
}
