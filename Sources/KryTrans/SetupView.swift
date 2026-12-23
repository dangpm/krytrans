import SwiftUI

@MainActor
final class KeyState: ObservableObject {
    @Published var key = ""
    @Published var status = ""
    @Published var ok = Claude.credentials() != nil
    @Published var busy = false
    func save() {
        let k = Claude.clean(key); guard !k.isEmpty, !busy else { return }
        busy = true; status = "Đang kiểm…"; let team = Claude.isTeam(k)
        Task {
            if let e = await Claude.check(k) { status = e }
            else if KeyStore.save(k) { key = ""; status = (team ? "Mã team" : "API key") + " dùng được, đã cất trong Keychain của máy này." }
            else { status = "Không cất được vào Keychain." }
            ok = Claude.credentials(refresh: true) != nil; busy = false
        }
    }
}

struct KeyField: View {
    @ObservedObject var k: KeyState
    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 8) {
                SecureField("API key hoặc mã team", text: $k.key, prompt: Text(k.ok ? "Đã có. Dán key hoặc mã khác để thay" : "sk-ant-… hoặc kt-…")).labelsHidden().font(.vi(13)).onSubmit { k.save() }.field(9)
                Button(k.busy ? "Đang kiểm" : "Lưu") { k.save() }.buttonStyle(Pill(tone: k.key.isEmpty ? .soft : .main)).disabled(k.key.isEmpty || k.busy)
            }
            if !k.status.isEmpty { Text(k.status).font(.vi(12)).foregroundStyle(Ink.dim) }
        }
    }
}

/// Màn thiết lập lần đầu cho từng người trong team.
struct SetupView: View {
    @ObservedObject var ui: SettingsState
    @ObservedObject var k: KeyState
    var importTeam: () -> Void
    var finish: () -> Void

    var body: some View {
        HStack(spacing: 0) {
            VStack(alignment: .leading, spacing: 0) {
                AppIcon(size: 92).padding(.leading, -9)
                Text("KryTrans").font(.vi(26, .bold)).padding(.top, 10)
                Text("Nhắn tiếng Việt, người kia đọc tiếng Anh.").font(.vi(14)).foregroundStyle(.white.opacity(0.82)).fixedSize(horizontal: false, vertical: true).padding(.top, 4)
                Spacer()
                VStack(alignment: .leading, spacing: 14) {
                    hint("⌥C", "Khung chat WeChat"); hint("⌥D", "Dịch chữ bôi đen"); hint("⌥E", "Đổi câu đang gõ")
                }
            }.padding(28).frame(width: 272).frame(maxHeight: .infinity, alignment: .leading).foregroundStyle(.white).background(Mesh()).environment(\.colorScheme, .dark)
            VStack(alignment: .leading, spacing: 24) {
                step("API key hoặc mã team", k.ok, "Tạo key ở platform.claude.com, hoặc xin mã team của người quản lý. Dùng mã team thì câu cần dịch đi qua hub của team; hub không lưu nội dung.") { KeyField(k: k) }
                step("Quyền Trợ năng", ui.trusted, "Để app lấy chữ bạn bôi đen và đưa câu dịch vào ô chat.") { if !ui.trusted { Button("Bật quyền") { TextBridge.askPermission() }.buttonStyle(Pill(tone: .main)) } }
                step("Bộ từ của team", nil, "Có file .json từ người quản lý thì nạp, không có thì bỏ qua.") { Button("Nạp file…", action: importTeam).buttonStyle(Pill()) }
                Spacer(minLength: 0)
                Text("Câu cần dịch được gửi tới Claude. Khung chat WeChat tự dịch các tin đang hiện khi khung mở. App không bao giờ tự gửi tin.")
                    .font(.vi(12)).foregroundStyle(Ink.dim).fixedSize(horizontal: false, vertical: true)
                Button("Bắt đầu dùng", action: finish).buttonStyle(Pill(tone: .main, big: true)).disabled(!k.ok || !ui.trusted)
            }.padding(28).frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        }
        .frame(width: 720, height: 520).background(Ink.bg).foregroundStyle(Ink.text).tint(Ink.accent).ignoresSafeArea()
        .onReceive(Timer.publish(every: 1, on: .main, in: .common).autoconnect()) { _ in if ui.trusted != TextBridge.trusted { ui.trusted.toggle() } }
    }

    private func hint(_ k: String, _ t: String) -> some View { HStack(spacing: 12) { Keys(combo: k, size: 28); Text(t).font(.vi(13, .medium)) } }

    private func step<V: View>(_ t: String, _ done: Bool?, _ d: String, @ViewBuilder _ v: () -> V) -> some View {
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: done == true ? "checkmark.circle.fill" : "circle").font(.system(size: 19)).foregroundStyle(done == true ? Ink.good : Ink.dim)
            VStack(alignment: .leading, spacing: 7) {
                Text(t).font(.vi(15, .semibold)); Text(d).font(.vi(13)).foregroundStyle(Ink.dim).fixedSize(horizontal: false, vertical: true); v()
            }.frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}
