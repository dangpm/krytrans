import SwiftUI

struct PanelView: View {
    @ObservedObject var c: Controller
    @FocusState private var focus: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            header
            if c.mode == .manual { input }
            if !(c.mode == .manual && c.output.isEmpty && c.phase == .done) { result }
            if !c.note.isEmpty { Text(c.note).font(.vi(12)).foregroundStyle(Ink.dim).fixedSize(horizontal: false, vertical: true) }
            if c.phase == .done, !c.output.isEmpty { actions }
            TeachView(t: c.teach, english: c.target == .en ? c.output : c.source, send: c.sendFeedback)
        }
        .padding(18)
        .frame(width: FloatingPanel.width, alignment: .leading)
        .fixedSize(horizontal: false, vertical: true)
        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { c.panel.layoutPanel(height: $0) }
        .frame(maxHeight: .infinity, alignment: .top)
        .overlay(alignment: .top) { if c.phase == .waiting || c.phase == .streaming { Working() } }
        .shell()
    }

    private var header: some View {
        HStack(spacing: 8) {
            if c.mode == .manual && c.output.isEmpty && c.phase == .done { Text("Dịch nhanh").font(.vi(13, .semibold)) }
            else {
                HStack(spacing: 6) {
                    Text(c.target == .en ? "Việt" : "Gốc").foregroundStyle(Ink.dim)
                    Image(systemName: "arrow.right").font(.system(size: 9, weight: .bold)).foregroundStyle(Ink.accent)
                    Text(c.target.short)
                }.font(.vi(12.5, .semibold)).accessibilityElement(children: .combine)
            }
            if !c.appName.isEmpty { Text(c.appName).font(.vi(12)).foregroundStyle(Ink.dim) }
            Spacer()
            IconButton("xmark", "Đóng (Esc)", size: 24) { c.close() }
        }
    }

    private var input: some View {
        VStack(alignment: .leading, spacing: 10) {
            TextField("Gõ hoặc dán câu tiếng Việt hay tiếng Anh", text: $c.source, axis: .vertical)
                .font(.vi(16)).lineLimit(2...8).focused($focus).onSubmit { c.submitManual() }.field(13).onAppear { focus = true }
            HStack(spacing: 8) {
                Button("Dịch câu vừa copy") { c.pasteFromClipboard() }.buttonStyle(Pill())
                if !TextBridge.trusted { Button("Bật quyền") { TextBridge.askPermission() }.buttonStyle(Pill()) }
                Spacer()
                Button("Dịch") { c.submitManual() }.buttonStyle(Pill(tone: .main))
                    .disabled(c.source.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            }
        }
    }

    @ViewBuilder private var result: some View {
        switch c.phase {
        case .failed(let m):
            VStack(alignment: .leading, spacing: 10) {
                Text(m).font(.vi(15, .medium)).foregroundStyle(Ink.bad).fixedSize(horizontal: false, vertical: true)
                if !c.source.isEmpty { Button("Dịch lại") { c.retry() }.buttonStyle(Pill(tone: .main)) }
            }
        case .waiting:
            Text(c.source.isEmpty ? "Đang lấy chữ…" : c.source).font(c.target == .en ? .vi(15) : .en(16)).foregroundStyle(Ink.dim).lineLimit(3)
        default:
            if c.editing {
                TextField("", text: $c.output, axis: .vertical).font(c.target == .en ? .en(19) : .vi(18)).lineLimit(1...12).field(13)
            } else if c.output.count > 900 {
                ScrollView { translated }.frame(height: 360)
            } else { translated }
            if c.target == .en, c.phase == .done {
                VStack(alignment: .leading, spacing: 4) {
                    Text("Người nhận sẽ hiểu là").font(.vi(11.5, .medium)).foregroundStyle(Ink.dim)
                    Text(c.back.isEmpty ? "Đang kiểm nghĩa…" : c.back).font(.vi(14)).foregroundStyle(c.back.isEmpty ? Ink.dim : Ink.text)
                        .textSelection(.enabled).fixedSize(horizontal: false, vertical: true)
                }.card(13)
            }
        }
    }

    private var translated: some View {
        Text(c.output).font(c.target == .en ? .en(20, .medium) : .vi(18, .medium)).lineSpacing(4).textSelection(.enabled)
            .frame(maxWidth: .infinity, alignment: .leading).fixedSize(horizontal: false, vertical: true)
    }

    private var actions: some View {
        HStack(spacing: 6) {
            Button { c.copy() } label: { Label(c.copied ? "Đã chép" : "Sao chép", systemImage: c.copied ? "checkmark" : "doc.on.doc") }.buttonStyle(Pill(tone: c.mode == .write ? .soft : .main))
            if c.whole {
                Button("Thay lại") { c.replace(with: c.output, message: "Đã thay bản mới. Đọc lại rồi tự bấm gửi.") }.buttonStyle(Pill()).help("Đưa bản đang hiện vào ô chat")
                Button("Câu gốc") { c.replace(with: c.original, message: "Đã trả lại câu gốc của bạn.") }.buttonStyle(Pill()).help("Trả lại câu tiếng Việt")
            }
            Spacer(minLength: 0)
            Button("Góp ý") { c.teach.asking.toggle(); c.panel.focus() }.buttonStyle(Pill(tone: .ghost)).help("Nói chỗ chưa đúng, lần sau app dịch theo")
            IconButton("text.book.closed", "Học từ trong câu này") { c.teach.load(c.target == .en ? c.output : c.source) }
            IconButton(c.learned ? "bookmark.fill" : "bookmark", c.learned ? "Đã nhớ" : "Nhớ cách dịch này") { c.learn() }.disabled(c.learned)
            Menu {
                Button("Lịch sự hơn") { c.retry("Make it more polite.") }
                Button("Thân mật hơn") { c.retry("Make it more casual and warm.") }
                Button("Ngắn hơn") { c.retry("Make it shorter without losing any fact.") }
                Button("Dịch lại") { c.retry() }
                Divider()
                Button("Tự sửa câu này") { c.editing = true; c.learned = false; c.panel.focus() }
            } label: { Image(systemName: "ellipsis").font(.system(size: 12, weight: .bold)).foregroundStyle(Ink.dim).frame(width: 28, height: 28).contentShape(Circle()) }
                .menuStyle(.button).buttonStyle(.plain).menuIndicator(.hidden).fixedSize().help("Chỉnh câu").accessibilityLabel("Chỉnh câu")
        }
    }
}
