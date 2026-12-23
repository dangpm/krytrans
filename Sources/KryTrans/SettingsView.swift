import SwiftUI
import ServiceManagement

@MainActor
final class SettingsState: ObservableObject {
    @Published var tab: Int
    @Published var trusted = TextBridge.trusted
    @Published var login = SMAppService.mainApp.status == .enabled
    @Published var loginError = ""
    init(tab: Int) { self.tab = tab }
}

struct SettingsView: View {
    @ObservedObject var ui: SettingsState
    @ObservedObject var mem = Memory.shared
    @ObservedObject var k: KeyState
    var rebind: () -> Void = {}
    var team: (Bool) -> Void = { _ in }
    private let tabs = [("Bộ nhớ", "brain"), ("Từ điển", "character.book.closed"), ("Đã học", "sparkle"), ("Chung", "slider.horizontal.3")]

    var body: some View {
        HStack(spacing: 0) {
            VStack(alignment: .leading, spacing: 4) {
                ForEach(Array(tabs.enumerated()), id: \.offset) { i, t in
                    Button { ui.tab = i } label: {
                        HStack(spacing: 10) { Image(systemName: t.1).font(.system(size: 13, weight: .semibold)).frame(width: 18).foregroundStyle(ui.tab == i ? Ink.accent : Ink.dim); Text(t.0).font(.vi(13.5, .semibold)) }
                            .foregroundStyle(ui.tab == i ? Ink.text : Ink.dim).padding(.horizontal, 10).frame(maxWidth: .infinity, alignment: .leading).frame(height: 34)
                            .background(ui.tab == i ? Ink.raised : .clear, in: RoundedRectangle(cornerRadius: 10, style: .continuous)).contentShape(Rectangle())
                    }.buttonStyle(.plain).accessibilityAddTraits(ui.tab == i ? .isSelected : [])
                }
                Spacer()
                if let e = mem.saveError { Text(e).font(.vi(11)).foregroundStyle(Ink.bad) }
            }.padding(.top, 44).padding([.horizontal, .bottom], 12).frame(width: 168).background(Ink.card)
            ScrollView {
                VStack(alignment: .leading, spacing: 22) {
                    switch ui.tab { case 0: memory; case 1: terms; case 2: learned; default: general }
                }.padding(.top, 30).padding([.horizontal, .bottom], 26).frame(maxWidth: .infinity, alignment: .leading)
            }.id(ui.tab)
        }
        .frame(width: 720, height: 580).background(Ink.bg).foregroundStyle(Ink.text).tint(Ink.accent).ignoresSafeArea()
        .onReceive(Timer.publish(every: 1.5, on: .main, in: .common).autoconnect()) { _ in if ui.trusted != TextBridge.trusted { ui.trusted.toggle() } }
    }

    private func title(_ t: String, _ d: String? = nil) -> some View {
        VStack(alignment: .leading, spacing: 3) { Text(t).font(.vi(16, .bold)); if let d { Text(d).font(.vi(13)).foregroundStyle(Ink.dim).fixedSize(horizontal: false, vertical: true) } }
    }
    private func block<V: View>(_ t: String, _ d: String? = nil, @ViewBuilder _ v: () -> V) -> some View {
        VStack(alignment: .leading, spacing: 10) { title(t, d); v() }
    }

    @ViewBuilder private var memory: some View {
        block("Về bạn", "Bạn làm gì, hay nhắn với ai, xưng hô thế nào. Càng rõ, câu dịch càng đúng.") {
            TextField("Ví dụ: Tôi quản lý quán ăn, hay nhắn với nhà cung cấp", text: $mem.data.about, axis: .vertical).font(.vi(14)).lineSpacing(3).lineLimit(6...10).textFieldStyle(.plain).card(14)
        }
        block("Giọng văn", "Cách bạn muốn câu tiếng Anh nghe như thế nào.") {
            TextField("Thân thiện, ngắn gọn", text: $mem.data.style, axis: .vertical).font(.vi(14)).lineSpacing(3).lineLimit(4...8).textFieldStyle(.plain).card(14)
        }
    }

    @ViewBuilder private var terms: some View {
        HStack(alignment: .top) {
            title("Từ điển riêng", "Để trống ô bên phải thì giữ nguyên, không dịch.")
            Spacer()
            Button { mem.data.terms.insert(Term(), at: 0) } label: { Label("Thêm từ", systemImage: "plus") }.buttonStyle(Pill(tone: .main))
        }
        VStack(spacing: 8) {
            ForEach($mem.data.terms) { $t in
                HStack(spacing: 8) {
                    TextField("Từ gốc", text: $t.source).font(.vi(13.5, .semibold)).field(9)
                    Image(systemName: "arrow.right").font(.system(size: 10, weight: .bold)).foregroundStyle(Ink.accent)
                    TextField("Giữ nguyên", text: $t.target).font(.vi(13.5)).field(9)
                    IconButton("trash", "Xoá từ") { let id = t.id; mem.data.terms.removeAll { $0.id == id } }
                }
            }
        }
    }

    @ViewBuilder private var learned: some View {
        block("Luật rút từ góp ý", "Mỗi lần bạn góp ý, app rút thành một luật và dịch theo từ đó về sau.") {
            group(mem.data.rules.isEmpty, "Chưa có. Bấm Góp ý khi một câu dịch chưa đúng.") {
                ForEach(mem.data.rules.reversed()) { r in line(Text(r.text).font(.vi(14)), r.contact.map { "Chỉ khi nhắn với \($0)" }) { mem.data.rules.removeAll { $0.id == r.id } } }
            }
        }
        block("Câu bạn đã duyệt", "App bắt chước giọng của những câu này.") {
            group(mem.data.examples.isEmpty, "Chưa có. Bấm dấu trang khi gặp câu ưng ý.") {
                ForEach(mem.data.examples.suffix(60).reversed()) { e in line(Text(e.target).font(.en(15)), e.source) { mem.data.examples.removeAll { $0.id == e.id } } }
            }
        }
        block("Ghi chú về người nhắn") {
            group(mem.data.contacts.isEmpty, "Chưa có. Thêm trong khung chat WeChat.") {
                ForEach(mem.data.contacts.keys.sorted(), id: \.self) { n in line(Text(n).font(.vi(14, .semibold)), mem.data.contacts[n]) { mem.data.contacts[n] = nil } }
            }
        }
    }
    private func group<V: View>(_ empty: Bool, _ msg: String, @ViewBuilder _ v: () -> V) -> some View {
        VStack(alignment: .leading, spacing: 14) { if empty { Text(msg).font(.vi(13)).foregroundStyle(Ink.dim) } else { v() } }.card()
    }
    private func line(_ a: Text, _ b: String?, _ del: @escaping () -> Void) -> some View {
        HStack(alignment: .top) {
            VStack(alignment: .leading, spacing: 3) { a; if let b { Text(b).font(.vi(12.5)).foregroundStyle(Ink.dim) } }.fixedSize(horizontal: false, vertical: true)
            Spacer()
            IconButton("trash", "Xoá", size: 26, action: del)
        }
    }

    @ViewBuilder private var general: some View {
        block("Phím tắt") {
            VStack(spacing: 14) {
                hotkey("Mở khung chat WeChat", $mem.data.chatKey, ["⌥C", "⌥G", "⌃⌥C", "⌥⌘G"])
                hotkey("Dịch chữ đang bôi đen", $mem.data.readKey, ["⌥D", "⌥T", "⌃⌥D", "⌥⌘D"])
                hotkey("Đổi câu đang gõ sang tiếng Anh", $mem.data.writeKey, ["⌥E", "⌥R", "⌃⌥E", "⌥⌘E"])
            }.card()
        }
        block("Dịch bằng") {
            HStack(spacing: 10) {
                model("Sonnet 5.6", "Tự nhiên hơn", "claude-sonnet-5-6"); model("Haiku 5.5", "Rẻ hơn nhiều", "claude-haiku-5-5")
            }
        }
        block("API key hoặc mã team", "Dùng mã team thì câu cần dịch đi qua hub của team rồi tới Claude. Hub không lưu nội dung.") { KeyField(k: k).card() }
        block("Team", "Chia sẻ giọng văn, từ điển và luật chung. File không chứa API key, câu chat hay ghi chú về người.") {
            HStack(spacing: 8) { Button("Xuất file…") { team(true) }; Button("Nạp file…") { team(false) } }.buttonStyle(Pill())
        }
        block("Máy này") {
            VStack(spacing: 14) {
                HStack { Text("Quyền Trợ năng"); Spacer()
                    if ui.trusted { Label("Đã bật", systemImage: "checkmark.circle.fill").foregroundStyle(Ink.good) } else { Button("Bật quyền") { TextBridge.askPermission() }.buttonStyle(Pill(tone: .main)) } }
                HStack { Text("Tự mở khung chat khi vào WeChat"); Spacer(); Toggle("Tự mở khung chat khi vào WeChat", isOn: $mem.data.autoChat).labelsHidden().toggleStyle(.switch) }
                HStack { Text("Mở cùng máy"); Spacer(); Toggle("Mở cùng máy", isOn: $ui.login).labelsHidden().toggleStyle(.switch) }
                if !ui.loginError.isEmpty { Text(ui.loginError).foregroundStyle(Ink.bad) }
            }.font(.vi(13.5)).card()
            .onChange(of: ui.login) { _, on in
                guard on != (SMAppService.mainApp.status == .enabled) else { return }
                do { if on { try SMAppService.mainApp.register() } else { try SMAppService.mainApp.unregister() }; ui.loginError = "" }
                catch { ui.loginError = error.localizedDescription; ui.login = SMAppService.mainApp.status == .enabled }
            }
        }
    }
    private func hotkey(_ t: String, _ b: Binding<String>, _ all: [String]) -> some View {
        HStack {
            Text(t).font(.vi(13.5)); Spacer()
            Menu { ForEach(all, id: \.self) { x in Button(x) { b.wrappedValue = x; rebind() } } } label: { HStack(spacing: 8) { Keys(combo: b.wrappedValue); Image(systemName: "chevron.down").font(.system(size: 9, weight: .bold)).foregroundStyle(Ink.dim) } }
                .menuStyle(.button).buttonStyle(.plain).menuIndicator(.hidden).fixedSize().accessibilityLabel("\(t), đang là \(b.wrappedValue)")
        }
    }
    private func model(_ t: String, _ d: String, _ id: String) -> some View {
        let on = mem.data.model == id
        return Button { mem.data.model = id } label: {
            HStack { VStack(alignment: .leading, spacing: 3) { Text(t).font(.vi(14, .semibold)); Text(d).font(.vi(12.5)).foregroundStyle(Ink.dim) }; Spacer()
                Image(systemName: on ? "checkmark.circle.fill" : "circle").font(.system(size: 17)).foregroundStyle(on ? Ink.accent : Ink.dim) }
                .card(14).overlay { RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(on ? Ink.accent : .clear, lineWidth: 1.5) }.contentShape(Rectangle())
        }.buttonStyle(.plain).accessibilityAddTraits(on ? .isSelected : [])
    }
}
