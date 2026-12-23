import AppKit
import SwiftUI
import UniformTypeIdentifiers

@MainActor
final class AppDelegate: NSObject, NSApplicationDelegate, NSMenuDelegate {
    private var item: NSStatusItem!
    private var settings: NSWindow?
    private var learn: NSWindow?
    private var setup: NSWindow?
    private let settingsUI = SettingsState(tab: 0)
    private let keyUI = KeyState()
    private let learnUI = LearnState()

    func applicationDidFinishLaunching(_ n: Notification) {
        let args = CommandLine.arguments
        installEditMenu()
        if let i = args.firstIndex(of: "--translate"), args.count > i + 2 { return cli(args[i + 1], args[i + 2]) }
        if let i = args.firstIndex(of: "--shots"), args.count > i + 1 { return shots(URL(fileURLWithPath: args[i + 1])) }

        if args.contains("--selftest") { return selftest() }

        item = NSStatusBar.system.statusItem(withLength: NSStatusItem.squareLength)
        item.button?.image = NSImage(systemSymbolName: "translate", accessibilityDescription: "Dịch nhanh")
        let menu = NSMenu(); menu.delegate = self; item.menu = menu
        bind()
        Claude.prewarm()
        // Chỉ khi thử: chạy với QT_SNAP=<thư mục> để app tự chụp khung của nó mỗi giây.
        if let d = ProcessInfo.processInfo.environment["QT_SNAP"] {
            Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { [weak self] _ in MainActor.assumeIsolated {
                for (n, w) in [("chat", Chat.shared.panel as NSPanel), ("panel", Controller.shared.panel)] {
                    let u = URL(fileURLWithPath: d).appendingPathComponent("\(n).png")
                    if w.isVisible, let v = w.contentView { self?.save(v, u) } else { try? FileManager.default.removeItem(at: u) }
                }
            } }
        }
        if !TextBridge.trusted || Claude.credentials() == nil { openSetup() }
        NSWorkspace.shared.notificationCenter.addObserver(forName: NSWorkspace.didActivateApplicationNotification, object: nil, queue: .main) { n in
            let id = (n.userInfo?[NSWorkspace.applicationUserInfoKey] as? NSRunningApplication)?.bundleIdentifier
            MainActor.assumeIsolated {
                if id == ChatReader.bundle, Memory.shared.data.autoChat, TextBridge.trusted, !Chat.shared.isOpen { Chat.shared.open(focus: false) }
            }
        }
    }

    func bind() {
        let m = Memory.shared.data
        let a = HotKeys.shared.set(1, m.readKey) { Controller.shared.read() }
        let b = HotKeys.shared.set(2, m.writeKey) {
            if Chat.shared.isOpen, NSWorkspace.shared.frontmostApplication?.bundleIdentifier == ChatReader.bundle { Chat.shared.submitFromBox() }
            else { Controller.shared.write() }
        }
        let c = HotKeys.shared.set(3, m.chatKey) { Chat.shared.toggle() }
        if !a || !b || !c {
            let al = NSAlert(); al.messageText = "Phím \(!a ? m.readKey : !b ? m.writeKey : m.chatKey) đang bị app khác dùng"
            al.informativeText = "Chọn phím khác trong Cài đặt, mục Chung."; al.runModal()
        }
    }

    func menuNeedsUpdate(_ menu: NSMenu) {
        menu.removeAllItems()
        func add(_ t: String, _ s: Selector) { menu.addItem(withTitle: t, action: s, keyEquivalent: "").target = self }
        let m = Memory.shared.data
        let hint = menu.addItem(withTitle: "\(m.readKey) dịch chữ bôi đen, \(m.writeKey) đổi câu đang gõ", action: nil, keyEquivalent: "")
        hint.isEnabled = false
        menu.addItem(.separator())
        add("Khung chat WeChat (\(m.chatKey))", #selector(chat))
        add("Mở ô dịch", #selector(manual))
        let due = Vocab.shared.due.count
        add(due > 0 ? "Học từ, \(due) từ cần ôn" : "Học từ", #selector(showLearn))
        add("Quên ngữ cảnh vừa dịch", #selector(forget))
        add("Bộ nhớ và cài đặt…", #selector(showSettings))
        menu.addItem(.separator())
        menu.addItem(withTitle: "Thoát", action: #selector(NSApplication.terminate(_:)), keyEquivalent: "")
    }

    @objc private func manual() { Controller.shared.panel.place(near: nil); Controller.shared.openBlank() }
    @objc private func forget() { Memory.shared.forgetRecent() }
    @objc private func showSettings() { openSettings(tab: 0) }

    @objc private func chat() { Chat.shared.open() }
    @objc private func showLearn() { openLearn(tab: Vocab.shared.due.isEmpty ? 1 : 0) }

    private func openLearn(tab: Int) {
        learnUI.tab = tab; learnUI.shown = false; learnUI.done = 0
        if learn == nil { learn = window("Học từ", LearnView(ui: learnUI)) }
        NSApp.activate(); learn?.makeKeyAndOrderFront(nil)
    }
    private func openSetup() {
        if setup == nil {
            setup = window("KryTrans", SetupView(ui: settingsUI, k: keyUI, importTeam: { [weak self] in self?.team(export: false) }, finish: { [weak self] in self?.setup?.close(); if ChatReader.app != nil { Chat.shared.open() } }))
        }
        NSApp.activate(); setup?.makeKeyAndOrderFront(nil)
    }
    private func window<V: View>(_ title: String, _ v: V) -> NSWindow {
        let w = NSWindow(contentViewController: NSHostingController(rootView: v))
        w.title = title; w.styleMask = [NSWindow.StyleMask.titled, .closable, .fullSizeContentView]
        w.titlebarAppearsTransparent = true; w.titleVisibility = .hidden; w.isMovableByWindowBackground = true; w.backgroundColor = NSColor(Ink.bg); w.isReleasedWhenClosed = false; w.center()
        return w
    }

    private func team(export: Bool) {
        do {
            if export {
                let p = NSSavePanel(); p.nameFieldStringValue = "krytrans-team.json"
                if p.runModal() == .OK, let u = p.url { try Memory.shared.exportTeam().write(to: u, options: .atomic) }
            } else {
                let p = NSOpenPanel(); p.allowedContentTypes = [.json]
                guard p.runModal() == .OK, let u = p.url else { return }
                try Memory.shared.importTeam(Data(contentsOf: u))
                let a = NSAlert(); a.messageText = "Đã nạp bộ từ của team"; a.runModal()
            }
        } catch {
            let a = NSAlert(); a.messageText = export ? "Không xuất được file" : "File này không đúng định dạng"; a.informativeText = error.localizedDescription; a.runModal()
        }
    }

    private func openSettings(tab: Int) {
        settingsUI.tab = tab
        if settings == nil {
            settings = window("KryTrans", SettingsView(ui: settingsUI, k: keyUI, rebind: { [weak self] in self?.bind() }, team: { [weak self] in self?.team(export: $0) }))
        }
        NSApp.activate(); settings?.makeKeyAndOrderFront(nil)
    }

    /// App thanh menu không có menu Edit thì ⌘C/⌘V/⌘Z không chạy trong ô nhập.
    private func installEditMenu() {
        let main = NSMenu(), holder = NSMenuItem(), e = NSMenu(title: "Edit")
        e.addItem(withTitle: "Undo", action: Selector(("undo:")), keyEquivalent: "z")
        e.addItem(withTitle: "Cut", action: #selector(NSText.cut(_:)), keyEquivalent: "x")
        e.addItem(withTitle: "Copy", action: #selector(NSText.copy(_:)), keyEquivalent: "c")
        e.addItem(withTitle: "Paste", action: #selector(NSText.paste(_:)), keyEquivalent: "v")
        e.addItem(withTitle: "Select All", action: #selector(NSText.selectAll(_:)), keyEquivalent: "a")
        e.addItem(withTitle: "Close", action: #selector(NSWindow.performClose(_:)), keyEquivalent: "w")
        holder.submenu = e; main.addItem(holder); NSApp.mainMenu = main
    }

    // MARK: chế độ thử

    private func cli(_ lang: String, _ text: String) {
        Task {
            let t0 = Date(); var first: Double?
            do {
                let r = try await Translator.translate(text, to: lang == "vi" ? .vi : .en) { _ in first = first ?? Date().timeIntervalSince(t0) }
                print(String(format: "[%.2fs → %.2fs] ", first ?? 0, Date().timeIntervalSince(t0)) + r); exit(0)
            } catch { print("LỖI: " + Claude.friendly(error)); exit(1) }
        }
    }

    /// Kiểm lõi. Bắt buộc QT_DATA_DIR để không đụng bộ nhớ thật.
    private func selftest() {
        guard ProcessInfo.processInfo.environment["QT_DATA_DIR"] != nil else { print("Cần đặt QT_DATA_DIR"); exit(2) }
        var bad = 0
        func check(_ n: String, _ ok: Bool) { print(ok ? "ĐẠT " : "HỎNG", n); if !ok { bad += 1 } }
        Task {
            let old = #"{"about":"x","style":"y","terms":[],"examples":[],"model":"claude-haiku-5-5","readKey":"⌥D","writeKey":"⌥E"}"#
            let m = try? JSONDecoder().decode(MemoryData.self, from: Data(old.utf8))
            check("đọc bộ nhớ bản cũ", m?.about == "x" && m?.model == "claude-haiku-5-5" && m?.chatKey == "⌥C")
            var c = Card(term: "a", meaning: "", example: "", exampleVi: ""); let t = Date(); var gaps: [Int] = []
            for _ in 0..<5 { c = Spacing.apply(c, .good, now: t); gaps.append(Int(c.due.timeIntervalSince(t) / 86400)) }
            check("khoảng ôn dài dần \(gaps)", gaps == [1, 3, 7, 16, 35] && c.mastered)
            c = Spacing.apply(c, .forgot, now: t); check("quên thì ôn lại sau 10 phút", c.level == 0 && c.due.timeIntervalSince(t) == 600)
            check("bỏ mốc giờ và nhãn ảnh", !ChatReader.isMessage("Saturday 16:19") && !ChatReader.isMessage("[Photo]") && ChatReader.isMessage("See you at 16:19") && !ChatReader.isMessage("Yesterday 4:19 PM") && !ChatReader.isMessage("Dec 3, 2026 16:19") && ChatReader.isMessage("meeting 10:10"))
            let mem = Memory.shared
            mem.data.rules = [Rule(text: "riêng", contact: "Ken"), Rule(text: "chung", contact: nil)]
            mem.data.examples = (0..<60).map { Example(source: "câu số \($0) nói về hàng hoá", target: "t\($0)") } + [Example(source: "bảng hiệu xong chưa", target: "Is the signage done?")] + (0..<6).map { Example(source: "khác \($0)", target: "o\($0)") }
            check("chọn đúng câu giống", mem.examples(for: "bảng hiệu").contains { $0.target == "Is the signage done?" } && mem.examples(for: "bảng hiệu").count <= 15)
            let pack = String(decoding: (try? mem.exportTeam()) ?? Data(), as: UTF8.self)
            check("file team không lộ luật riêng, câu chat", pack.contains("chung") && !pack.contains("riêng") && !pack.contains("signage") && !pack.contains("Ken"))
            mem.data.rules = []; mem.data.examples = []
            let r = await mem.takeFeedback(source: "gửi em báo giá nha", bad: "Send me the quote.", reason: "nghe ra lệnh quá, khi nhờ người khác thì phải lịch sự, dùng could you", contact: "Ken")
            print("     luật:", r?.text ?? "không có"); check("góp ý thành luật", r != nil)
            for q in ["nhờ em gửi lại hợp đồng giúp anh nha", "kiểm tra lại số lượng giúp mình với"] {
                let after = (try? await Translator.translate(q, to: .en, contact: "Ken")) ?? "lỗi"
                print("     dịch sau góp ý:", after); check("lần sau theo luật", after.lowercased().contains("could you"))
            }
            let mine = (try? await Translator.translate("mai mình gửi báo giá cho bạn nha", to: .en, contact: "Ken")) ?? "lỗi"
            print("     câu không phải nhờ:", mine); check("luật không áp nhầm", !mine.lowercased().contains("could you") && mine != "lỗi")
            let p = (try? await Vocab.phrases(in: "Heads up, the supplier fell through so we might have to push the opening back.")) ?? []
            print("     từ:", p.map { "\($0.term) = \($0.meaning)" }.joined(separator: "; ")); check("chọn từ đáng học", (1...4).contains(p.count))
            if let f = p.first { Vocab.shared.add(f); Vocab.shared.add(f) }
            check("không lưu trùng từ", Vocab.shared.cards.count == 1)
            check("key sai bị từ chối", await Claude.check("sk-ant-sai") != nil)
            let wrong = await Claude.check("kt-sai"); print("     mã team sai:", wrong ?? "?"); check("mã team sai bị từ chối", wrong?.contains("Mã team") == true)
            let code = "kt-" + String(repeating: "a", count: 31) + "-"
            check("lấy đúng mã từ lời nhắn", Claude.clean("Mã KryTrans của An: \(code)\n\n1. Tải app") == code && Claude.clean(" sk-ant-ngan ") == "sk-ant-ngan")
            print(bad == 0 ? "TẤT CẢ ĐẠT" : "\(bad) HỎNG"); exit(bad == 0 ? 0 : 1)
        }
    }

    private func shots(_ dir: URL) {
        let args = CommandLine.arguments
        Task {
            if args.contains("--light") { NSApp.appearance = NSAppearance(named: .aqua) } else { NSApp.appearance = NSAppearance(named: .darkAqua) }
            let c = Controller.shared
            for (name, mode) in [("read", Controller.Mode.read), ("write", .write), ("manual", .manual)] {
                c.panel.place(near: nil); c.demo(mode); c.panel.present(c)
                try? await Task.sleep(for: .milliseconds(500))
                save(c.panel.contentView!, dir.appendingPathComponent("\(name).png"))
            }
            c.close()
            Chat.shared.demo(); Chat.shared.panel.show(Chat.shared, beside: nil)
            try? await Task.sleep(for: .milliseconds(500))
            save(Chat.shared.panel.contentView!, dir.appendingPathComponent("chat.png")); Chat.shared.panel.orderOut(nil)
            if ProcessInfo.processInfo.environment["QT_DATA_DIR"] != nil {   // chỉ thêm từ mẫu vào kho thử
                Vocab.shared.add(Phrase(term: "get back to", meaning: "trả lời lại sau", example: "I'll get back to you tomorrow.", example_vi: "Mai tôi trả lời bạn."))
            }
            for t in [2, 0, 1] {   // 2 = mặt trước thẻ
                openLearn(tab: t % 2); learnUI.shown = t == 0; try? await Task.sleep(for: .milliseconds(500))
                save(learn!.contentView!, dir.appendingPathComponent("learn\(t).png"))
            }
            learn?.close(); openSetup(); try? await Task.sleep(for: .milliseconds(500))
            save(setup!.contentView!, dir.appendingPathComponent("setup.png")); setup?.close()
            for t in 0...3 {
                settings = nil; openSettings(tab: t)
                try? await Task.sleep(for: .milliseconds(500))
                save(settings!.contentView!, dir.appendingPathComponent("settings\(t).png")); settings?.close()
            }
            exit(0)
        }
    }

    private func save(_ v: NSView, _ url: URL) {
        guard let r = v.bitmapImageRepForCachingDisplay(in: v.bounds) else { return }
        v.cacheDisplay(in: v.bounds, to: r)
        try? r.representation(using: .png, properties: [:])?.write(to: url)
        print(url.lastPathComponent, v.bounds.size)
    }
}

let app = NSApplication.shared
app.setActivationPolicy(.accessory)
let delegate = MainActor.assumeIsolated { AppDelegate() }
app.delegate = delegate
app.run()
