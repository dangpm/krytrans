import SwiftUI

/// Phần học dùng chung cho mọi khung: góp ý và từ đáng học.
@MainActor
final class Teach: ObservableObject {
    @Published var asking = false
    @Published var text = ""
    @Published var status = ""
    @Published var rule: Rule?
    @Published var phrases: [Phrase]?
    @Published var loading = false
    private var job: Task<Void, Never>?

    func reset() { job?.cancel(); asking = false; text = ""; status = ""; rule = nil; phrases = nil; loading = false }
    func take() -> String { let t = text.trimmingCharacters(in: .whitespacesAndNewlines); text = ""; if !t.isEmpty { asking = false }; return t }

    func learn(source: String, bad: String, reason: String, contact: String?) {
        rule = nil; status = "Đang rút kinh nghiệm…"
        Task {
            rule = await Memory.shared.takeFeedback(source: source, bad: bad, reason: reason, contact: contact)
            status = rule.map { ($0.contact.map { "Đã nhớ khi nhắn với \($0): " } ?? "Đã nhớ: ") + $0.text } ?? "Đã sửa câu này. Góp ý chỉ đúng riêng câu này nên không lưu thành luật."
        }
    }
    func undo() {
        if let r = rule { Memory.shared.data.rules.removeAll { $0.id == r.id } }
        rule = nil; status = "Đã bỏ luật đó."
    }
    func load(_ english: String) {
        job?.cancel(); phrases = nil; loading = true; status = ""
        job = Task {
            do { let p = try await Vocab.phrases(in: english); if !Task.isCancelled { phrases = p } }
            catch { if !Task.isCancelled { status = Claude.friendly(error) } }
            if !Task.isCancelled { loading = false }
        }
    }
}

struct TeachView: View {
    @ObservedObject var t: Teach
    var english: String
    var send: () -> Void
    @FocusState private var focus: Bool

    var body: some View {
        if t.asking || !t.status.isEmpty || t.loading || t.phrases != nil {
            VStack(alignment: .leading, spacing: 10) {
                if t.asking {
                    HStack(spacing: 6) {
                        TextField("Chưa đúng chỗ nào? Ví dụ: nghe hơi gắt", text: $t.text)
                            .textFieldStyle(.plain).font(.vi(13)).focused($focus).onSubmit(send).onAppear { focus = true }
                        IconButton("arrow.up", "Sửa lại theo góp ý", tone: .main, size: 26, action: send).disabled(t.text.trimmingCharacters(in: .whitespaces).isEmpty)
                    }.padding(.leading, 12).padding(5).background(Ink.raised, in: Capsule())
                }
                if !t.status.isEmpty {
                    HStack(alignment: .firstTextBaseline, spacing: 6) {
                        Image(systemName: t.rule == nil ? "ellipsis.bubble" : "sparkle").font(.system(size: 11, weight: .bold)).foregroundStyle(Ink.accent)
                        Text(t.status).font(.vi(12)).foregroundStyle(Ink.dim).fixedSize(horizontal: false, vertical: true)
                        if t.rule != nil { Button("Bỏ") { t.undo() }.buttonStyle(.plain).font(.vi(12, .semibold)).underline() }
                    }
                }
                if t.loading { Text("Đang chọn từ đáng học…").font(.vi(12)).foregroundStyle(Ink.dim) }
                if let p = t.phrases {
                    if p.isEmpty { Text("Câu này không có từ nào đáng học thêm.").font(.vi(12)).foregroundStyle(Ink.dim) }
                    ForEach(p, id: \.self) { PhraseRow(p: $0) }
                }
            }.frame(maxWidth: .infinity, alignment: .leading).transition(.opacity)
        }
    }
}

struct PhraseRow: View {
    @ObservedObject var vocab = Vocab.shared
    var p: Phrase
    var body: some View {
        HStack(spacing: 8) {
            IconButton("speaker.wave.2.fill", "Nghe \(p.term)", size: 26) { vocab.speak(p.term) }
            VStack(alignment: .leading, spacing: 1) {
                Text(p.term).font(.en(15, .semibold))
                Text(p.meaning).font(.vi(12)).foregroundStyle(Ink.dim)
            }.fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 4)
            if vocab.has(p.term) { IconButton("checkmark", "Đã lưu, bấm để bỏ", size: 26) { vocab.remove(p.term) } }
            else { IconButton("plus", "Lưu \(p.term) vào sổ từ", tone: .main, size: 26) { vocab.add(p) } }
        }
    }
}
