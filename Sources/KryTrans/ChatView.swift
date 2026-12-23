import SwiftUI

struct ChatView: View {
    @ObservedObject var c: Chat
    @ObservedObject var teach: Teach
    @ObservedObject var replyTeach: Teach
    @ObservedObject var mem = Memory.shared
    @FocusState private var focus: Bool

    var body: some View {
        VStack(spacing: 0) {
            header.padding(12)
            if c.noteOpen { contactNote.padding(.horizontal, 12).padding(.bottom, 10) }
            if c.found { messages } else { empty }
            composer.padding(12)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .shell()
        .animation(.snappy(duration: 0.22), value: c.step).animation(.snappy(duration: 0.22), value: c.noteOpen)
        .onChange(of: c.focusTick) { focus = true }
    }

    private var header: some View {
        HStack(spacing: 10) {
            Avatar(name: c.contact)
            VStack(alignment: .leading, spacing: 1) {
                Text(c.contact.isEmpty ? "KryTrans" : c.contact).font(.vi(14, .semibold)).lineLimit(1)
                Text(mem.data.contacts[c.contact] ?? "Tự dịch các tin đang hiện").font(.vi(11.5)).foregroundStyle(Ink.dim).lineLimit(1)
            }
            Spacer()
            if !c.contact.isEmpty { IconButton("square.and.pencil", "Ghi chú về người này") { c.noteOpen.toggle(); c.panel.makeKeyAndOrderFront(nil) } }
            IconButton("xmark", "Đóng") { c.close() }
        }
    }

    private var contactNote: some View {
        TextField("Người này là ai, xưng hô thế nào? Ví dụ: sếp người Anh, nói lịch sự", text: Binding(
            get: { mem.data.contacts[c.contact] ?? "" }, set: { mem.data.contacts[c.contact] = $0.isEmpty ? nil : $0 }), axis: .vertical)
            .font(.vi(13)).lineLimit(2...4).field()
    }

    private var empty: some View {
        VStack(spacing: 14) {
            Keys(combo: "⌥C", size: 40, main: true)
            Text("Chọn một cuộc chat trong WeChat").font(.vi(15, .semibold))
            Text("Bản dịch sẽ tự hiện ở đây.").font(.vi(13)).foregroundStyle(Ink.dim)
        }.frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private var messages: some View {
        ScrollViewReader { p in
            ScrollView {
                VStack(alignment: .leading, spacing: 10) { ForEach(c.rows) { row($0).id($0.id) } }.padding(.horizontal, 12).padding(.bottom, 4)
            }
            .scrollIndicators(.never)
            .defaultScrollAnchor(.bottom)
            .onChange(of: c.rows) { if let l = c.rows.last { withAnimation(.snappy(duration: 0.25)) { p.scrollTo(l.id, anchor: .bottom) } } }
            .onChange(of: c.vi) { if c.opened == nil, let l = c.rows.last { p.scrollTo(l.id, anchor: .bottom) } }
        }.frame(maxHeight: .infinity)
    }

    @ViewBuilder private func row(_ r: Chat.Row) -> some View {
        let own = c.original(r.text), open = c.opened == r.id
        VStack(alignment: own == nil ? .leading : .trailing, spacing: 8) {
            VStack(alignment: .leading, spacing: 6) {
                if let e = c.errors[r.text] { Text(e).font(.vi(13)).foregroundStyle(Ink.bad); Button("Dịch lại") { c.retry(r.text) }.buttonStyle(Pill()) }
                else if let t = own ?? c.vi[r.text] { Text(t).font(.vi(15)).lineSpacing(2.5) }
                else { Working().frame(width: 120).padding(.vertical, 6) }
                if c.vi[r.text] != r.text {
                    Text(r.text).font(.en(13)).foregroundStyle(own == nil ? Ink.dim : Ink.onAccentDim).lineLimit(open ? nil : 2)
                }
            }
            .foregroundStyle(own == nil ? Ink.text : Ink.onAccent)
            .fixedSize(horizontal: false, vertical: true)
            .padding(.horizontal, 14).padding(.vertical, 11)
            .background(own == nil ? Ink.card : Ink.accent, in: UnevenRoundedRectangle(topLeadingRadius: 18, bottomLeadingRadius: own == nil ? 5 : 18, bottomTrailingRadius: own == nil ? 18 : 5, topTrailingRadius: 18, style: .continuous))
            .contentShape(Rectangle())
            .onTapGesture { withAnimation(.snappy(duration: 0.22)) { c.openRow(r) } }
            .accessibilityAddTraits(.isButton).accessibilityHint("Mở học từ và góp ý")
            if open {
                HStack(spacing: 6) {
                    Button { teach.load(r.text) } label: { Label("Học từ", systemImage: "text.book.closed") }
                    Button { Vocab.shared.speak(r.text) } label: { Label("Nghe", systemImage: "speaker.wave.2") }
                    if own == nil { Button { teach.asking.toggle(); c.panel.makeKeyAndOrderFront(nil) } label: { Label("Góp ý", systemImage: "hand.thumbsdown") } }
                }.buttonStyle(Pill())
                TeachView(t: teach, english: r.text) { c.feedback(on: r.text) }.padding(.horizontal, 4)
            }
        }
        .frame(maxWidth: .infinity, alignment: own == nil ? .leading : .trailing)
        .padding(own == nil ? .trailing : .leading, 36)
    }

    private var composer: some View {
        VStack(alignment: .leading, spacing: 0) {
            if c.step != .idle, c.step != .sent {
                reply.padding(14)
                Rectangle().fill(Ink.line).frame(height: 1)
            }
            HStack(alignment: .bottom, spacing: 6) {
                TextField("Gõ tiếng Việt", text: $c.input, axis: .vertical)
                    .textFieldStyle(.plain).font(.vi(15)).lineLimit(1...5).focused($focus).onSubmit { c.submit() }.padding(.vertical, 7)
                IconButton("arrow.up", "Dịch sang tiếng Anh (Enter)", tone: .main, size: 32) { c.submit() }
                    .disabled(c.input.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            }.padding(.leading, 14).padding(7)
            if !c.note.isEmpty || c.step == .sent {
                Text(c.note.isEmpty ? "Đã gửi. Gõ tiếp câu sau." : c.note).font(.vi(12)).foregroundStyle(Ink.dim).padding(.horizontal, 14).padding(.bottom, 10)
            }
        }.background(Ink.card, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
    }

    private var reply: some View {
        VStack(alignment: .leading, spacing: 10) {
            if !c.english.isEmpty { Text(c.english).font(.en(17, .medium)).lineSpacing(3).textSelection(.enabled) }
            if c.step == .translating { Working() }
            else if !c.english.isEmpty {
                Text(c.back.isEmpty ? "Đang kiểm nghĩa…" : c.back).font(.vi(12.5)).foregroundStyle(Ink.dim)
            }
            switch c.step {
            case .ready:
                HStack(spacing: 8) { Keycap(t: "⏎", size: 24, main: true); Text("Bấm Enter trong WeChat để gửi").font(.vi(12.5, .semibold)) }
            case .blocked:
                Text("Ô chat đang có chữ khác, hoặc bạn đang ở app khác, nên chưa thay.").font(.vi(12.5))
                Button("Thay bằng câu này") { c.replaceAnyway() }.buttonStyle(Pill(tone: .main))
            case .failed(let m):
                Text(m).font(.vi(12.5)).foregroundStyle(Ink.bad)
                if c.english.isEmpty { Button("Thử lại") { c.input = c.source; c.submit() }.buttonStyle(Pill(tone: .main)) }
            default: EmptyView()
            }
            if !c.english.isEmpty, c.step != .translating {
                HStack(spacing: 6) {
                    Button("Góp ý") { replyTeach.asking.toggle(); c.panel.makeKeyAndOrderFront(nil) }
                    Button("Sửa câu Việt") { c.editAgain() }
                    Spacer(minLength: 0)
                    IconButton("bookmark", "Nhớ cách viết này cho lần sau") { c.approve() }
                    IconButton("speaker.wave.2", "Nghe") { Vocab.shared.speak(c.english) }
                    IconButton("doc.on.doc", "Sao chép") { c.copy() }
                }.buttonStyle(Pill())
            }
            TeachView(t: replyTeach, english: c.english) { c.feedbackOnReply() }
        }
        .fixedSize(horizontal: false, vertical: true).frame(maxWidth: .infinity, alignment: .leading)
    }
}
