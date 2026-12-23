import AppKit
import SwiftUI

@MainActor
final class Controller: ObservableObject {
    static let shared = Controller()
    enum Mode { case read, write, manual }
    enum Phase: Equatable { case waiting, streaming, done, failed(String) }

    @Published var mode = Mode.read
    @Published var phase = Phase.done
    @Published var source = ""
    @Published var output = ""
    @Published var back = ""
    @Published var target = Lang.vi
    @Published var note = ""            // dòng báo nhỏ dưới bản dịch
    @Published var whole = false        // đã thay cả ô chat nên đổi lại được
    @Published var editing = false
    @Published var learned = false
    @Published var copied = false

    let teach = Teach()
    private var app: NSRunningApplication?
    private var contact: String?
    private var job: Task<Void, Never>?
    private var backJob: Task<Void, Never>?
    let panel = FloatingPanel()

    var appName: String { app?.localizedName ?? "" }
    private var memoryKey: String { contact ?? app?.bundleIdentifier ?? "" }
    var original: String { source }

    // MARK: phím tắt

    func read() {
        begin(.read)
        job = Task {
            guard let t = await TextBridge.selection() else { return openManual() }
            source = t
            await run(to: Translator.isVietnamese(t) ? .en : .vi)
        }
    }

    func write() {
        begin(.write)
        guard TextBridge.trusted else { return openManual() }
        job = Task {
            switch await TextBridge.draft() {
            case .empty: openManual()
            case .tooLong: fail("Ô này nhiều chữ quá. Bôi đen đúng đoạn cần dịch rồi bấm lại nhé.")
            case .notTextBox: fail("Bấm chuột vào ô đang gõ rồi thử lại nhé.")
            case let .text(t, whole):
                source = t; self.whole = whole
                await run(to: .en)
                if phase == .done { await insert(output, selectAll: whole) }
            }
        }
    }

    private func begin(_ m: Mode) {
        job?.cancel(); backJob?.cancel()
        if let f = NSWorkspace.shared.frontmostApplication, f.processIdentifier != getpid() { app = f }
        contact = app?.bundleIdentifier == ChatReader.bundle && TextBridge.trusted ? ChatReader.shared.read()?.contact : nil
        teach.reset()
        mode = m; phase = .waiting; source = ""; output = ""; back = ""; note = ""
        whole = false; editing = false; learned = false; copied = false
        // Đọc trước khi hiện khung để không cướp tiêu điểm của ô chat.
        panel.place(near: m == .write ? app.flatMap { TextBridge.anchor(pid: $0.processIdentifier) } : nil)
        panel.present(self)
    }

    func openManual() {
        guard !Task.isCancelled else { return }
        mode = .manual; phase = .done
        if !TextBridge.trusted { note = "Chưa có quyền Trợ năng nên chưa lấy được chữ tự động." }
        panel.focus()
    }

    func openBlank() { begin(.manual); openManual() }

    func submitManual() {
        let t = source.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !t.isEmpty else { return }
        job?.cancel(); backJob?.cancel(); learned = false; editing = false; note = ""
        job = Task { await run(to: Translator.isVietnamese(t) ? .en : .vi) }
    }

    func pasteFromClipboard() {
        guard let t = NSPasteboard.general.string(forType: .string) else { return }
        source = t; submitManual()
    }

    // MARK: dịch

    private func run(to lang: Lang, extra: String? = nil) async {
        guard !Task.isCancelled else { return }
        target = lang; output = ""; back = ""; phase = .waiting
        let src = source, id = memoryKey, who = contact; teach.phrases = nil
        do {
            let r = try await Translator.translate(src, to: lang, key: id, contact: who, extra: extra) { [weak self] s in
                guard !Task.isCancelled else { return }
                self?.output = s; self?.phase = .streaming
            }
            guard !Task.isCancelled else { return }
            output = r; phase = .done
            Memory.shared.remember(source: src, target: r, key: id)
            if lang == .en { checkBack() }
        } catch {
            if Task.isCancelled || Claude.isCancel(error) { return }
            fail(Claude.friendly(error))
        }
    }

    private func fail(_ m: String) { guard !Task.isCancelled else { return }; output = ""; phase = .failed(m) }

    /// Dịch ngược độc lập (không đưa câu gốc) để người dùng thấy đúng câu tiếng Anh đang nói gì.
    private func checkBack() {
        backJob?.cancel(); back = ""
        let en = output
        backJob = Task {
            let r = await Translator.back(en)
            guard !Task.isCancelled else { return }
            back = r ?? "Chưa dịch ngược được."
        }
    }

    func retry(_ extra: String? = nil) {
        guard !source.isEmpty else { return }
        job?.cancel(); backJob?.cancel(); learned = false; editing = false; note = ""
        let previous = output
        job = Task {
            await run(to: target, extra: extra.map { Translator.revise(previous, $0) })
        }
    }

    /// Góp ý: sửa ngay câu này và rút thành luật cho lần sau.
    func sendFeedback() {
        let why = teach.take(); guard !why.isEmpty, !output.isEmpty else { return }
        teach.learn(source: source, bad: output, reason: why, contact: contact)
        retry(why)
    }

    // MARK: đưa vào ô chat

    private func insert(_ text: String, selectAll: Bool) async {
        guard let app, !Task.isCancelled else { return }
        panel.yieldFocus()
        if NSWorkspace.shared.frontmostApplication?.processIdentifier != app.processIdentifier {
            note = "Bạn đã chuyển sang app khác nên tôi chưa thay chữ. Bấm Sao chép để dán."
            whole = false
            return
        }
        await TextBridge.paste(text, selectAll: selectAll)
        note = "Đã thay trong \(appName). Đọc lại rồi tự bấm gửi."
    }

    func replace(with text: String, message: String) {
        guard let app else { return }
        job?.cancel()
        job = Task {
            panel.yieldFocus()
            app.activate()
            try? await Task.sleep(for: .milliseconds(120))
            await insert(text, selectAll: true)
            if note.hasPrefix("Đã thay") { note = message }
        }
    }

    func copy() {
        NSPasteboard.general.clearContents()
        NSPasteboard.general.setString(output, forType: .string)
        copied = true
        Task { try? await Task.sleep(for: .seconds(1.4)); copied = false }
    }

    func learn() {
        Memory.shared.learn(source: source, target: output)
        learned = true
        if editing { editing = false; if target == .en { checkBack() } }
    }

    func close() { job?.cancel(); backJob?.cancel(); panel.dismiss() }

    // MARK: dữ liệu mẫu để chụp giao diện

    func demo(_ m: Mode) {
        mode = m; phase = .done; whole = m == .write
        if m == .read {
            source = "Hey mate, the supplier fell through so we might have to push the opening to the 14th. Can you sort out the signage before then?"
            output = "Chào bạn, bên nhà cung cấp hủy kèo rồi nên có thể mình phải dời ngày khai trương sang ngày 14. Bạn lo được vụ bảng hiệu trước hôm đó không?"
            target = .vi
        } else {
            source = m == .manual ? "" : "cái này để anh tính lại đã, chứ giá đó thì hơi căng, bên em bớt thêm được xíu nào ko"
            output = m == .manual ? "" : "Let me redo the numbers on this first, that price is a bit steep. Any chance you can knock a little more off?"
            back = m == .manual ? "" : "Để tôi tính lại con số trước đã, giá đó hơi cao. Bên bạn có thể bớt thêm một chút không?"
            note = m == .manual ? "" : "Đã thay trong WeChat. Đọc lại rồi tự bấm gửi."
            target = .en
        }
    }
}

/// Khung nổi không cướp tiêu điểm: app chat vẫn là app đang gõ.
@MainActor
final class FloatingPanel: NSPanel {
    private var anchorTop: NSPoint?      // góc trên trái, khung nở xuống dưới
    private var monitors: [Any] = []
    static let width: CGFloat = 480

    init() {
        super.init(contentRect: NSRect(x: 0, y: 0, width: Self.width, height: 120),
                   styleMask: [.borderless, .nonactivatingPanel], backing: .buffered, defer: true)
        isFloatingPanel = true; level = .popUpMenu
        collectionBehavior = [.canJoinAllSpaces, .fullScreenAuxiliary, .transient]
        backgroundColor = .clear; isOpaque = false; hasShadow = true
        hidesOnDeactivate = false; becomesKeyOnlyIfNeeded = true; isMovableByWindowBackground = true
        isReleasedWhenClosed = false; animationBehavior = .none
    }
    override var canBecomeKey: Bool { true }

    func place(near window: NSRect?) {
        let mouse = NSEvent.mouseLocation
        let screen = (NSScreen.screens.first { $0.frame.contains(window.map { NSPoint(x: $0.midX, y: $0.midY) } ?? mouse) } ?? NSScreen.main)?.visibleFrame ?? .zero
        var p = NSPoint(x: mouse.x + 12, y: mouse.y - 18)
        if let w = window {
            // Đặt ở bên còn nhiều chỗ hơn; layoutPanel ép vào màn hình nên chỉ đè phần thiếu.
            p.y = w.maxY - 60
            p.x = screen.maxX - w.maxX >= w.minX - screen.minX ? w.maxX + 12 : w.minX - Self.width - 12
        }
        anchorTop = p
    }

    func present(_ c: Controller) {
        if contentView is NSHostingView<PanelView> == false {
            let h = NSHostingView(rootView: PanelView(c: c)); h.sizingOptions = []
            contentView = h
        }
        layoutPanel(height: max(frame.height, 96))
        if !isVisible {
            alphaValue = 0
            orderFrontRegardless()
            NSAnimationContext.runAnimationGroup { $0.duration = 0.12; animator().alphaValue = 1 }
        }
        HotKeys.shared.set(99, code: 53, mods: 0) { c.close() }   // Esc chỉ bị giữ khi khung đang mở
        if monitors.isEmpty, let m = NSEvent.addGlobalMonitorForEvents(matching: [.leftMouseDown, .rightMouseDown], handler: { _ in
            // Dịch tin nhận thì bấm ra ngoài là đóng; đang trả lời thì giữ để còn đối chiếu.
            if c.mode == .read { c.close() }
        }) { monitors.append(m) }
    }

    func layoutPanel(height: CGFloat) {
        guard let a = anchorTop else { return }
        let s = (NSScreen.screens.first { $0.frame.contains(a) } ?? NSScreen.main)?.visibleFrame ?? .zero
        let h = min(height, s.height - 24)
        let x = min(max(a.x, s.minX + 8), s.maxX - Self.width - 8)
        let y = min(max(a.y - h, s.minY + 8), s.maxY - h - 8)
        setFrame(NSRect(x: x, y: y, width: Self.width, height: h), display: true)
        invalidateShadow()
    }

    override func setFrameOrigin(_ p: NSPoint) { super.setFrameOrigin(p); anchorTop = NSPoint(x: p.x, y: p.y + frame.height) }

    func focus() { makeKeyAndOrderFront(nil) }

    /// Trả bàn phím về app chat trước khi dán.
    func yieldFocus() {
        guard isKeyWindow else { return }
        orderOut(nil); orderFrontRegardless()
    }

    func dismiss() {
        HotKeys.shared.clear(99)
        monitors.forEach(NSEvent.removeMonitor); monitors = []
        orderOut(nil)
    }
}
