import SwiftUI

@MainActor
final class LearnState: ObservableObject {
    @Published var tab = 0
    @Published var shown = false
    @Published var query = ""
    @Published var found: [Phrase] = []
    @Published var busy = false
    @Published var error = ""
    @Published var done = 0
    func lookup() {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines); guard !q.isEmpty, !busy else { return }
        busy = true; error = ""; found = []
        Task {
            do { found = try await Vocab.phrases(in: "", only: q) } catch { self.error = Claude.friendly(error) }
            busy = false
        }
    }
}

struct LearnView: View {
    @Environment(\.colorScheme) private var scheme
    @ObservedObject var ui: LearnState
    @ObservedObject var v = Vocab.shared
    @Environment(\.accessibilityReduceMotion) private var still

    var body: some View {
        VStack(spacing: 18) {
            Segments(items: ["Ôn hôm nay", "Sổ từ"], pick: $ui.tab)
            if ui.tab == 0 { review } else { list }
        }
        .padding(.top, 14).padding([.horizontal, .bottom], 24).frame(width: 560, height: 580, alignment: .top).background(Ink.bg).foregroundStyle(Ink.text).tint(Ink.accent).ignoresSafeArea()
    }

    @ViewBuilder private var review: some View {
        if let c = v.due.first {
            let total = ui.done + v.due.count
            VStack(spacing: 18) {
                HStack(spacing: 12) {
                    GeometryReader { g in
                        Capsule().fill(Ink.raised).overlay(alignment: .leading) { Capsule().fill(Ink.accent).frame(width: max(6, g.size.width * CGFloat(ui.done) / CGFloat(max(total, 1)))) }
                    }.frame(height: 6)
                    Text("Còn \(v.due.count) từ").font(.vi(12.5, .semibold)).foregroundStyle(Ink.dim).monospacedDigit()
                }
                flash(c)
                if ui.shown {
                    HStack(spacing: 10) {
                        answer("Quên", "10 phút nữa", "1", false) { grade(c, .forgot) }
                        answer("Nhớ", wait(c, .good), "2", true) { grade(c, .good) }
                        answer("Dễ quá", wait(c, .easy), "3", false) { grade(c, .easy) }
                    }
                } else {
                    Button { flip() } label: { HStack(spacing: 10) { Text("Lật thẻ"); Text("phím cách").font(.vi(12)).opacity(0.7) } }
                        .buttonStyle(Pill(tone: .main, big: true)).keyboardShortcut(.space, modifiers: []).frame(height: 56)
                }
            }
        } else {
            VStack(spacing: 14) {
                Spacer()
                Keycap(t: v.cards.isEmpty ? "?" : "✓", size: 76, main: true)
                Text(v.cards.isEmpty ? "Sổ từ còn trống" : ui.done > 0 ? "Xong hôm nay, đã ôn \(ui.done) lượt" : "Hôm nay không có từ cần ôn").font(.vi(22, .bold))
                Text(v.cards.isEmpty ? "Bấm Học từ dưới một tin nhắn, rồi lưu từ bạn muốn nhớ." : "App nhắc lại đúng lúc bạn sắp quên.").font(.vi(14)).foregroundStyle(Ink.dim)
                Spacer()
            }.frame(maxWidth: .infinity)
        }
    }

    private func flash(_ c: Card) -> some View {
        ZStack {
            face(true) { VStack(spacing: 18) {
                Text(c.term).font(.en(46, .semibold)).multilineTextAlignment(.center).minimumScaleFactor(0.5)
                Text(c.example).font(.en(17)).foregroundStyle(.white.opacity(0.82)).multilineTextAlignment(.center)
                IconButton("speaker.wave.2.fill", "Nghe", tone: .main, size: 40) { v.speak("\(c.term). \(c.example)") }
            } }.opacity(ui.shown ? 0 : 1).rotation3DEffect(.degrees(still ? 0 : ui.shown ? 180 : 0), axis: (0, 1, 0), perspective: 0.4)
            face { VStack(spacing: 16) {
                Text(c.term).font(.en(20, .semibold)).foregroundStyle(Ink.dim)
                Text(c.meaning).font(.vi(27, .bold)).multilineTextAlignment(.center).minimumScaleFactor(0.6)
                VStack(spacing: 4) { Text(c.example).font(.en(16)); Text(c.exampleVi).font(.vi(14)).foregroundStyle(Ink.dim) }.multilineTextAlignment(.center)
            } }.opacity(ui.shown ? 1 : 0).rotation3DEffect(.degrees(still ? 0 : ui.shown ? 0 : -180), axis: (0, 1, 0), perspective: 0.4)
        }.onTapGesture { flip() }
    }
    private func face<V: View>(_ front: Bool = false, @ViewBuilder _ v: () -> V) -> some View {
        v().padding(28).frame(maxWidth: .infinity, maxHeight: .infinity).foregroundStyle(front ? .white : Ink.text)
            .environment(\.colorScheme, front ? .dark : scheme).background { if front { Mesh() } else { Ink.card } }.clipShape(RoundedRectangle(cornerRadius: 28, style: .continuous))
    }
    private func flip() { withAnimation(.spring(duration: 0.45, bounce: 0.15)) { ui.shown.toggle() } }
    private func wait(_ c: Card, _ g: Grade) -> String { "\(Int((Spacing.apply(c, g).due.timeIntervalSinceNow / 86400).rounded())) ngày nữa" }
    private func grade(_ c: Card, _ g: Grade) { ui.shown = false; v.grade(c.id, g); if g != .forgot { ui.done += 1 } }

    private func answer(_ t: String, _ sub: String, _ key: String, _ main: Bool, _ a: @escaping () -> Void) -> some View {
        Button(action: a) {
            VStack(spacing: 2) { Text(t).font(.vi(15, .bold)); Text(sub).font(.vi(11.5)).opacity(0.75) }
                .frame(maxWidth: .infinity).frame(height: 56).foregroundStyle(main ? Ink.onAccent : Ink.text)
                .background(main ? Ink.accent : Ink.raised, in: RoundedRectangle(cornerRadius: 18, style: .continuous)).contentShape(Rectangle())
        }.buttonStyle(.plain).keyboardShortcut(KeyEquivalent(Character(key)), modifiers: []).help("Phím \(key)")
    }

    private var list: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 6) {
                TextField("Tra một từ tiếng Anh hoặc tiếng Việt", text: $ui.query).textFieldStyle(.plain).font(.vi(14)).onSubmit { ui.lookup() }
                IconButton("magnifyingglass", "Tra từ", tone: .main, size: 30) { ui.lookup() }.disabled(ui.busy)
            }.padding(.leading, 14).padding(5).background(Ink.card, in: Capsule())
            if ui.busy { Working() }
            if !ui.error.isEmpty { Text(ui.error).font(.vi(13)).foregroundStyle(Ink.bad) }
            ForEach(ui.found, id: \.self) { PhraseRow(p: $0).card(10) }
            HStack(alignment: .firstTextBaseline, spacing: 6) {
                Text("\(v.cards.count)").font(.en(26, .semibold)); Text("từ trong sổ").foregroundStyle(Ink.dim)
                Spacer()
                Text("\(v.cards.filter(\.mastered).count)").font(.en(26, .semibold)); Text("đã thuộc").foregroundStyle(Ink.dim)
            }.font(.vi(13))
            ScrollView {
                LazyVStack(spacing: 0) {
                    ForEach(v.cards.reversed()) { c in
                        HStack(spacing: 12) {
                            Strength(level: c.level)
                            VStack(alignment: .leading, spacing: 2) { Text(c.term).font(.en(16, .semibold)); Text(c.meaning).font(.vi(12.5)).foregroundStyle(Ink.dim) }
                            Spacer()
                            Text(c.mastered ? "Đã thuộc" : c.due <= Date() ? "Cần ôn" : "Ôn \(c.due.formatted(.dateTime.day().month(.twoDigits)))").font(.vi(12, .medium)).foregroundStyle(c.due <= Date() ? Ink.text : Ink.dim)
                            IconButton("speaker.wave.2", "Nghe \(c.term)") { v.speak(c.term) }
                            IconButton("trash", "Xoá \(c.term)") { v.remove(c.term) }
                        }.padding(.vertical, 10)
                        Rectangle().fill(Ink.line).frame(height: 1)
                    }
                }
            }.scrollIndicators(.never)
            if let e = v.saveError { Text(e).foregroundStyle(Ink.bad) }
        }
    }
}
