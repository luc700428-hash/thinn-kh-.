import ActivityKit
import AppIntents
import SwiftUI
import WidgetKit

/// The sign and the colour of each kind of event.
private struct Badge {
    let sign: String, tint: Color
    init(_ kind: String, _ color: UInt32) {
        let own: Color
        switch kind {
        case "quake": sign = "waveform.path.ecg"; own = Color(red: 1, green: 0.27, blue: 0.23)
        case "clock": sign = "timer"; own = Color(red: 1, green: 0.62, blue: 0.04)
        case "drive": sign = "car.fill"; own = Color(red: 0.20, green: 0.84, blue: 0.29)
        case "rain": sign = "cloud.rain.fill"; own = Color(red: 0.31, green: 0.66, blue: 1)
        case "warning": sign = "exclamationmark.triangle.fill"; own = Color(red: 1, green: 0.80, blue: 0)
        case "weather": sign = "cloud.sun.fill"; own = Color(red: 0.31, green: 0.66, blue: 1)
        default: sign = "bell.badge.fill"; own = Color(red: 0.24, green: 0.72, blue: 0.55)
        }
        let told = color != 0 && (kind == "drive" || kind == "warning")
        tint = told ? Color(.sRGB, red: Double(color >> 16 & 255) / 255, green: Double(color >> 8 & 255) / 255, blue: Double(color & 255) / 255) : own
    }
}

private typealias Context = ActivityViewContext<ThinnLive>

private extension ActivityViewContext where Attributes == ThinnLive {
    var look: Badge { Badge(attributes.kind, state.color) }
    var counts: Bool { if let until = state.until { return until > .now && !isStale }; return false }
    /// What there is least room for: the time left, else the few words, else how far it is.
    @ViewBuilder func short(_ width: CGFloat) -> some View {
        if let until = state.until, counts { Text(timerInterval: Date.now...until, countsDown: true).monospacedDigit().multilineTextAlignment(.trailing).contentTransition(.numericText(countsDown: true)).frame(maxWidth: width) }
        else if !state.brief.isEmpty { Text(state.brief).lineLimit(1).minimumScaleFactor(0.7) }
        else if state.part >= 0 { Text(state.part, format: .percent.precision(.fractionLength(0))) }
        else if state.until != nil { Image(systemName: "checkmark") }
        else { EmptyView() }
    }
}

private struct Sign: View {
    let look: Badge, size: CGFloat
    var body: some View {
        Image(systemName: look.sign).font(.system(size: size * 0.5, weight: .semibold)).foregroundStyle(look.tint)
            .frame(width: size, height: size).background(look.tint.opacity(0.18), in: RoundedRectangle(cornerRadius: size * 0.3, style: .continuous))
    }
}

private struct Presses: View {
    let c: Context
    var body: some View {
        if !c.state.buttons.isEmpty && !c.isStale {
            HStack(spacing: 10) {
                ForEach(c.state.buttons, id: \.n) { b in
                    Button(intent: PatIntent("notice:\(b.n):\(c.attributes.id)")) { Text(b.words).font(.subheadline.weight(.semibold)).lineLimit(1).frame(maxWidth: .infinity).padding(.vertical, 2) }
                        .buttonStyle(.bordered).buttonBorderShape(.capsule).tint(c.look.tint)
                }
            }
        }
    }
}

private struct Board: View {
    let c: Context
    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 12) {
                Sign(look: c.look, size: 42)
                VStack(alignment: .leading, spacing: 3) {
                    Text(c.state.title).font(.headline).lineLimit(2)
                    if !c.state.text.isEmpty { Text(c.state.text).font(.subheadline).foregroundStyle(.secondary).lineLimit(2) }
                }
                Spacer(minLength: 8)
                c.short(92).font(.system(.title, design: .rounded, weight: .bold)).foregroundStyle(c.look.tint)
            }
            if c.state.part >= 0 { ProgressView(value: min(1, c.state.part)).tint(c.look.tint) }
            Presses(c: c)
        }
    }
}

struct LiveWidget: Widget {
    /// A touch opens what the notice is about.
    private func page(_ id: String) -> URL? { URL(string: "thinnkhi://notice/" + (id.addingPercentEncoding(withAllowedCharacters: .alphanumerics) ?? "")) }

    var body: some WidgetConfiguration {
        ActivityConfiguration(for: ThinnLive.self) { Board(c: $0).padding(16).widgetURL(page($0.attributes.id)) } dynamicIsland: { c in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) { Sign(look: c.look, size: 40).padding(.leading, 4) }
                DynamicIslandExpandedRegion(.trailing) { c.short(88).font(.system(.title2, design: .rounded, weight: .bold)).foregroundStyle(c.look.tint).padding(.trailing, 4) }
                DynamicIslandExpandedRegion(.center) { Text(c.state.title).font(.headline).lineLimit(2).multilineTextAlignment(.center) }
                DynamicIslandExpandedRegion(.bottom) {
                    VStack(alignment: .leading, spacing: 8) {
                        if !c.state.text.isEmpty { Text(c.state.text).font(.subheadline).foregroundStyle(.secondary).lineLimit(2).frame(maxWidth: .infinity, alignment: .leading) }
                        if c.state.part >= 0 { ProgressView(value: min(1, c.state.part)).tint(c.look.tint) }
                        Presses(c: c)
                    }.padding(.horizontal, 4)
                }
            } compactLeading: { Image(systemName: c.look.sign).font(.system(size: 14, weight: .semibold)).foregroundStyle(c.look.tint) }
              compactTrailing: { c.short(52).font(.system(size: 15, weight: .bold, design: .rounded)).foregroundStyle(c.look.tint) }
              minimal: { Image(systemName: c.look.sign).font(.system(size: 13, weight: .semibold)).foregroundStyle(c.look.tint) }
              .keylineTint(c.look.tint).widgetURL(page(c.attributes.id))
        }
    }
}
