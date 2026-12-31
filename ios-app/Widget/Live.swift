import ActivityKit
import SwiftUI
import WidgetKit

private extension ThinnLive.ContentState {
    var tint: Color {
        guard color != 0 else { return Color(red: 0.24, green: 0.72, blue: 0.55) }
        return Color(.sRGB, red: Double(color >> 16 & 255) / 255, green: Double(color >> 8 & 255) / 255, blue: Double(color & 255) / 255)
    }
    /// What there is least room for: the time left, else the few words, else how far it is.
    @ViewBuilder var short: some View {
        if let until, until > .now { Text(timerInterval: Date.now...until, countsDown: true).monospacedDigit().multilineTextAlignment(.trailing).frame(maxWidth: 56) }
        else if !brief.isEmpty { Text(brief).lineLimit(1) }
        else if part >= 0 { Text(part, format: .percent.precision(.fractionLength(0))) }
        else { EmptyView() }
    }
}

private struct Board: View {
    let state: ThinnLive.ContentState
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 10) {
                Image("Mark").resizable().scaledToFit().frame(width: 30, height: 30)
                Text(state.title).font(.headline).lineLimit(2)
                Spacer(minLength: 8)
                state.short.font(.headline).foregroundStyle(state.tint)
            }
            if !state.text.isEmpty { Text(state.text).font(.subheadline).foregroundStyle(.secondary).lineLimit(3) }
            if state.part >= 0 { ProgressView(value: min(1, state.part)).tint(state.tint) }
        }
    }
}

struct LiveWidget: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: ThinnLive.self) { Board(state: $0.state).padding(16) } dynamicIsland: { c in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) { Image("Mark").resizable().scaledToFit().frame(width: 34, height: 34).padding(.leading, 4) }
                DynamicIslandExpandedRegion(.trailing) { c.state.short.font(.title3.bold()).foregroundStyle(c.state.tint).padding(.trailing, 4) }
                DynamicIslandExpandedRegion(.center) { Text(c.state.title).font(.headline).lineLimit(1) }
                DynamicIslandExpandedRegion(.bottom) {
                    VStack(alignment: .leading, spacing: 6) {
                        if !c.state.text.isEmpty { Text(c.state.text).font(.subheadline).foregroundStyle(.secondary).lineLimit(2).frame(maxWidth: .infinity, alignment: .leading) }
                        if c.state.part >= 0 { ProgressView(value: min(1, c.state.part)).tint(c.state.tint) }
                    }.padding(.horizontal, 4)
                }
            } compactLeading: { Image("Mark").resizable().scaledToFit().frame(width: 22, height: 22) }
              compactTrailing: { c.state.short.font(.caption.bold()).foregroundStyle(c.state.tint) }
              minimal: { Image("Mark").resizable().scaledToFit().frame(width: 20, height: 20) }
              .keylineTint(c.state.tint)
        }
    }
}
