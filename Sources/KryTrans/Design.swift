import SwiftUI

/// Ngôn ngữ thiết kế: tiếng Anh chữ có chân, tiếng Việt chữ không chân, phím tắt vẽ thành phím thật, tông navy và ngà của ~dang.pm.
enum Ink {
    private static func dyn(_ light: UInt32, _ dark: UInt32) -> Color {
        func c(_ h: UInt32) -> NSColor { NSColor(srgbRed: CGFloat(h >> 16 & 255) / 255, green: CGFloat(h >> 8 & 255) / 255, blue: CGFloat(h & 255) / 255, alpha: 1) }
        return Color(nsColor: NSColor(name: nil) { $0.bestMatch(from: [.aqua, .darkAqua]) == .darkAqua ? c(dark) : c(light) })
    }
    static let bg = dyn(0xF4F2ED, 0x0F1722)
    static let card = dyn(0xFFFFFF, 0x182333)
    static let raised = dyn(0xE9E7E0, 0x223044)
    static let hover = dyn(0xDCDAD2, 0x2D3D54)
    static let line = dyn(0xD9D9D5, 0x27364B)
    static let text = dyn(0x20252B, 0xF4F2ED)
    static let dim = dyn(0x5A616A, 0xA7B3C1)
    static let accent = dyn(0x172B45, 0x9DB4CB)
    static let accentHover = dyn(0x0F1F33, 0xB7C9DB)
    static let onAccent = dyn(0xFFFFFF, 0x10202F)
    static let onAccentDim = onAccent.opacity(0.76)
    static let good = dyn(0x1F5E7A, 0x8FC4D6)
    static let bad = dyn(0xA2432B, 0xE79C88)
}

extension Font {
    static func vi(_ s: CGFloat, _ w: Font.Weight = .regular) -> Font { .system(size: s, weight: w) }
    static func en(_ s: CGFloat, _ w: Font.Weight = .regular) -> Font { .system(size: s, weight: w, design: .serif) }
}

@MainActor final class Hover: ObservableObject { @Published var on = false }

enum Tone { case main, soft, ghost }

/// Nút của app: viên thuốc, có trạng thái rê chuột và lún khi bấm.
struct Pill: ButtonStyle {
    var tone = Tone.soft
    var big = false
    func makeBody(configuration: Configuration) -> some View { Face(c: configuration, tone: tone, big: big) }
    struct Face: View {
        let c: ButtonStyleConfiguration, tone: Tone, big: Bool
        @StateObject private var h = Hover()
        @Environment(\.isEnabled) private var on
        var body: some View {
            c.label.font(.vi(big ? 14 : 12.5, .semibold)).lineLimit(1).fixedSize()
                .padding(.horizontal, big ? 20 : 11).frame(height: big ? 40 : 28)
                .foregroundStyle(tone == .main ? Ink.onAccent : Ink.text)
                .background(fill, in: Capsule()).contentShape(Capsule())
                .scaleEffect(c.isPressed ? 0.96 : 1).opacity(on ? 1 : 0.4)
                .animation(.easeOut(duration: 0.12), value: c.isPressed).animation(.easeOut(duration: 0.12), value: h.on)
                .onHover { h.on = $0 && on }
        }
        private var fill: Color {
            switch tone {
            case .main: h.on ? Ink.accentHover : Ink.accent
            case .soft: h.on ? Ink.hover : Ink.raised
            case .ghost: h.on ? Ink.raised : .clear
            }
        }
    }
}

struct IconButton: View {
    var icon: String, label: String, tone = Tone.ghost, size: CGFloat = 28
    var action: () -> Void
    @StateObject private var h = Hover()
    @Environment(\.isEnabled) private var on
    init(_ icon: String, _ label: String, tone: Tone = .ghost, size: CGFloat = 28, action: @escaping () -> Void) {
        self.icon = icon; self.label = label; self.tone = tone; self.size = size; self.action = action
    }
    var body: some View {
        Button(action: action) {
            Image(systemName: icon).font(.system(size: size * 0.43, weight: .semibold)).frame(width: size, height: size)
                .foregroundStyle(tone == .main ? Ink.onAccent : h.on ? Ink.text : Ink.dim)
                .background(tone == .main ? (h.on ? Ink.accentHover : Ink.accent) : h.on ? Ink.raised : .clear, in: Circle()).contentShape(Circle())
        }.buttonStyle(.plain).opacity(on ? 1 : 0.35).onHover { h.on = $0 }.help(label).accessibilityLabel(label)
    }
}

/// Phím thật: mặt phím nổi trên thân phím.
struct Keycap: View {
    var t: String, size: CGFloat = 26, main = false
    var body: some View {
        let r = size * 0.26
        Text(t).font(.system(size: size * 0.46, weight: .semibold, design: .rounded)).foregroundStyle(main ? Ink.onAccent : Ink.text)
            .frame(minWidth: size, minHeight: size).padding(.horizontal, t.count > 1 ? size * 0.28 : 0)
            .background(main ? Ink.accent : Ink.raised, in: RoundedRectangle(cornerRadius: r, style: .continuous))
            .padding(.bottom, size * 0.11)
            .background(main ? Ink.accentHover : Ink.hover, in: RoundedRectangle(cornerRadius: r * 1.1, style: .continuous))
            .accessibilityLabel(t)
    }
}
struct Keys: View {
    var combo: String, size: CGFloat = 26, main = false
    var body: some View { HStack(spacing: size * 0.16) { ForEach(Array(combo.enumerated()), id: \.offset) { Keycap(t: String($0.element), size: size, main: main) } } }
}

/// Vệt sáng chạy ngang khi đang dịch.
struct Working: View {
    @Environment(\.accessibilityReduceMotion) private var still
    var body: some View {
        TimelineView(.animation(minimumInterval: 1 / 60, paused: still)) { t in
            GeometryReader { g in
                let x = still ? 0.5 : t.date.timeIntervalSinceReferenceDate.truncatingRemainder(dividingBy: 1.1) / 1.1
                Capsule().fill(Ink.accent).frame(width: g.size.width * 0.32).offset(x: g.size.width * (x * 1.32 - 0.32))
            }
        }.frame(height: 2.5).clipped().accessibilityLabel("Đang dịch")
    }
}

/// Thanh chọn mục có ô trượt.
struct Segments: View {
    var items: [String]
    @Binding var pick: Int
    @Namespace private var ns
    var body: some View {
        HStack(spacing: 2) {
            ForEach(Array(items.enumerated()), id: \.offset) { i, t in
                Button { withAnimation(.snappy(duration: 0.22)) { pick = i } } label: {
                    Text(t).font(.vi(12.5, .semibold)).foregroundStyle(pick == i ? Ink.text : Ink.dim).padding(.horizontal, 14).frame(height: 28)
                        .background { if pick == i { Capsule().fill(Ink.hover).matchedGeometryEffect(id: "s", in: ns) } }.contentShape(Capsule())
                }.buttonStyle(.plain).accessibilityAddTraits(pick == i ? .isSelected : [])
            }
        }.padding(3).background(Ink.card, in: Capsule())
    }
}

/// Độ nhớ của một từ: năm vạch.
struct Strength: View {
    var level: Int
    var body: some View {
        HStack(alignment: .bottom, spacing: 2.5) {
            ForEach(0..<5, id: \.self) { i in Capsule().fill(i < level ? Ink.accent : Ink.hover).frame(width: 4, height: 6 + CGFloat(i) * 2.5) }
        }.accessibilityLabel("Độ nhớ \(min(level, 5)) trên 5")
    }
}

extension View {
    func card(_ pad: CGFloat = 16) -> some View { padding(pad).frame(maxWidth: .infinity, alignment: .leading).background(Ink.card, in: RoundedRectangle(cornerRadius: 16, style: .continuous)) }
    func field(_ pad: CGFloat = 11) -> some View { textFieldStyle(.plain).padding(pad).background(Ink.raised, in: RoundedRectangle(cornerRadius: 12, style: .continuous)) }
    func shell(_ r: CGFloat = 20) -> some View {
        background(Ink.bg).foregroundStyle(Ink.text).tint(Ink.accent)
            .clipShape(RoundedRectangle(cornerRadius: r, style: .continuous))
            .overlay { RoundedRectangle(cornerRadius: r, style: .continuous).strokeBorder(Ink.line) }
    }
}

struct Avatar: View {
    var name: String, size: CGFloat = 32
    var body: some View {
        Text(String(name.first(where: \.isLetter) ?? "?").uppercased()).font(.en(size * 0.5, .semibold)).foregroundStyle(Ink.onAccent)
            .frame(width: size, height: size).background(Ink.accent, in: RoundedRectangle(cornerRadius: size * 0.32, style: .continuous)).accessibilityHidden(true)
    }
}

/// Nền gradient có hạt noise, sinh bằng scripts/make-icon.py.
struct Mesh: View {
    private static let image = Bundle.main.url(forResource: "mesh-dark", withExtension: "jpg").flatMap(NSImage.init(contentsOf:))
    var body: some View {
        if let i = Self.image { Color.clear.overlay { Image(nsImage: i).resizable().scaledToFill() }.clipped().accessibilityHidden(true) } else { Color(red: 0.09, green: 0.17, blue: 0.27) }
    }
}
struct AppIcon: View {
    var size: CGFloat
    /// Đọc thẳng file icon: applicationIconImage bị macOS đổi màu theo kiểu icon người dùng chọn.
    private static let image = Bundle.main.url(forResource: "AppIcon", withExtension: "icns").flatMap(NSImage.init(contentsOf:))
    var body: some View { Image(nsImage: Self.image ?? NSApp.applicationIconImage).resizable().frame(width: size, height: size).accessibilityHidden(true) }
}
