import AppIntents
import SwiftUI
import UIKit
import WidgetKit

/// One widget as the app has drawn it: the picture, and what on it moves or can be tapped.
struct Look {
    enum Part { case clock(Spot, Font_, String, TimeZone?), count(Spot, Font_, Date, Bool), hands(Spot), tap(Spot, String), open(Spot, String) }
    struct Spot { let x, y, w, h: CGFloat }
    struct Font_ { let size: CGFloat; let color: Color; let weight: Font.Weight; let gravity: Int }
    let picture: UIImage
    let parts: [Part]
    let whole: String?
    /// How wide it was drawn, in points.
    let width: CGFloat
    let language: Locale
    var ticks: Bool { parts.contains { if case .clock = $0 { return true }; if case .hands = $0 { return true }; return false } }

    init?(_ id: Int, night: Bool) {
        guard let d = Commons.folder?.appendingPathComponent("pictures") else { return nil }
        let name = "w\(id)" + (night ? "n" : "")
        guard let image = UIImage(contentsOfFile: d.appendingPathComponent(name + ".png").path) else { return nil }
        picture = image
        var parts: [Part] = [], whole: String?, language = Locale.current, width = image.size.width / 3
        let text = (try? String(contentsOf: d.appendingPathComponent(name + ".txt"), encoding: .utf8)) ?? ""
        for line in text.split(separator: "\n") {
            let f = line.split(separator: "\t", omittingEmptySubsequences: false).map(String.init)
            if f[0] == "lang", f.count > 1 { language = Locale(identifier: f[1]); continue }
            if f[0] == "size", f.count > 1, let w = Double(f[1]) { width = w; continue }
            if f[0] == "all", f.count > 1 { whole = f[1]; continue }
            guard f.count > 4, let x = Double(f[1]), let y = Double(f[2]), let w = Double(f[3]), let h = Double(f[4]) else { continue }
            let spot = Spot(x: x, y: y, w: w, h: h)
            var font: Font_?
            if f.count > 8, let size = Double(f[5]), let c = UInt32(f[6], radix: 16) {
                let color = Color(.sRGB, red: Double(c >> 16 & 255) / 255, green: Double(c >> 8 & 255) / 255, blue: Double(c & 255) / 255, opacity: Double(c >> 24) / 255)
                let n = Int(f[7]) ?? 400
                font = Font_(size: size, color: color, weight: n <= 200 ? .thin : n <= 300 ? .light : n <= 400 ? .regular : n <= 500 ? .medium : n <= 700 ? .bold : .black, gravity: Int(f[8]) ?? 0)
            }
            switch f[0] {
            case "clock": if let font, f.count > 9 { parts.append(.clock(spot, font, f[9], f.count > 10 && !f[10].isEmpty ? TimeZone(identifier: f[10]) : nil)) }
            case "count": if let font, f.count > 10, let ms = Double(f[9]) { parts.append(.count(spot, font, Date(timeIntervalSince1970: ms / 1000), f[10] == "true")) }
            case "hands": parts.append(.hands(spot))
            case "tap": if f.count > 5 { parts.append(.tap(spot, f[5])) }
            case "open": if f.count > 5 { parts.append(.open(spot, f[5])) }
            default: break
            }
        }
        self.parts = parts; self.whole = whole; self.width = width; self.language = language
    }
    static func hand(_ name: String) -> UIImage? { Commons.folder.flatMap { UIImage(contentsOfFile: $0.appendingPathComponent("pictures/\(name).png").path) } }
}

struct Moment: TimelineEntry {
    let date: Date
    let title: String
    var day: Look?
    var night: Look?
    var hour: UIImage?
    var minute: UIImage?
}

struct Pictures: TimelineProvider {
    let kind: String
    let title: String

    private func number(_ c: Context) -> Int {
        let f: Int
        switch c.family { case .systemSmall: f = 0; case .systemMedium: f = 1; case .systemLarge: f = 2; default: f = 3 }
        // The app draws it exactly this large next time.
        if let d = Commons.folder { try? "\(c.displaySize.width) \(c.displaySize.height)".write(to: d.appendingPathComponent("size-\(f).txt"), atomically: true, encoding: .utf8) }
        return Kinds.id(kind, f)
    }
    private func look(_ c: Context, _ at: Date) -> Moment {
        let id = number(c), day = Look(id, night: false), night = Look(id, night: true)
        let hands = (day ?? night)?.parts.contains { if case .hands = $0 { return true }; return false } ?? false
        return Moment(date: at, title: title, day: day ?? night, night: night ?? day, hour: hands ? Look.hand("hour") : nil, minute: hands ? Look.hand("minute") : nil)
    }
    func placeholder(in context: Context) -> Moment { look(context, .now) }
    func getSnapshot(in context: Context, completion: @escaping (Moment) -> Void) { completion(look(context, .now)) }
    func getTimeline(in context: Context, completion: @escaping (Timeline<Moment>) -> Void) {
        let now = Date(), first = look(context, now)
        guard first.day?.ticks == true else { completion(Timeline(entries: [first], policy: .after(now.addingTimeInterval(1800)))); return }
        // A clock: one entry a minute, each on the full minute.
        let minute = Calendar.current.dateInterval(of: .minute, for: now)?.start ?? now
        let rest = (1...60).map { Moment(date: minute.addingTimeInterval(Double($0) * 60), title: first.title, day: first.day, night: first.night, hour: first.hour, minute: first.minute) }
        completion(Timeline(entries: [first] + rest, policy: .atEnd))
    }
}

private extension Image {
    /// In its own colours also where the home screen is tinted.
    @ViewBuilder func own() -> some View { if #available(iOS 18.0, *) { widgetAccentedRenderingMode(.fullColor) } else { self } }
}
private func link(_ key: String) -> URL? { URL(string: "thinnkhi://tap/" + key.replacingOccurrences(of: "#", with: "%23")) }

struct Card: View {
    @Environment(\.colorScheme) private var scheme
    let moment: Moment

    var body: some View {
        GeometryReader { g in
            if let look = scheme == .dark ? moment.night : moment.day {
                let k = g.size.width / max(1, look.width)
                ZStack(alignment: .topLeading) {
                    Image(uiImage: look.picture).resizable().own().frame(width: g.size.width, height: g.size.height)
                    ForEach(look.parts.indices, id: \.self) { i in piece(look.parts[i], look, k) }
                }
            } else {
                VStack(spacing: 8) { Image("Mark").resizable().own().scaledToFit().frame(width: 44, height: 44); Text(LocalizedStringKey(moment.title)).font(.footnote.bold()).multilineTextAlignment(.center); Text("widget_waiting_sync").font(.caption2).foregroundStyle(.secondary) }
                    .padding(12).frame(width: g.size.width, height: g.size.height)
            }
        }
        .widgetURL(((scheme == .dark ? moment.night : moment.day)?.whole).flatMap(link))
        .containerBackground(for: .widget) { Color(.systemBackground) }
    }

    @ViewBuilder private func piece(_ part: Look.Part, _ look: Look, _ k: CGFloat) -> some View {
        switch part {
        case let .clock(s, f, pattern, zone): text(Text(time(pattern, zone, look.language)), s, f, k)
        case let .count(s, f, end, down):
            if down { text(Text(timerInterval: moment.date...max(end, moment.date.addingTimeInterval(1)), countsDown: true), s, f, k) }
            else { text(Text(timerInterval: end...end.addingTimeInterval(86400), countsDown: false), s, f, k) }
        case let .hands(s):
            let c = Calendar.current.dateComponents([.hour, .minute], from: moment.date), m = Double(c.minute ?? 0), h = Double((c.hour ?? 0) % 12) + m / 60, side = min(s.w, s.h) * k
            ZStack {
                if let i = moment.hour { Image(uiImage: i).resizable().own().rotationEffect(.degrees(h * 30)) }
                if let i = moment.minute { Image(uiImage: i).resizable().own().rotationEffect(.degrees(m * 6)) }
            }.frame(width: side, height: side).offset(x: s.x * k + (s.w * k - side) / 2, y: s.y * k + (s.h * k - side) / 2)
        case let .tap(s, key): Button(intent: PatIntent(key)) { Color.white.opacity(0.001) }.buttonStyle(.plain).frame(width: s.w * k, height: s.h * k).offset(x: s.x * k, y: s.y * k)
        case let .open(s, key): if let url = link(key) { Link(destination: url) { Color.white.opacity(0.001) }.frame(width: s.w * k, height: s.h * k).offset(x: s.x * k, y: s.y * k) }
        }
    }
    private func text(_ t: Text, _ s: Look.Spot, _ f: Look.Font_, _ k: CGFloat) -> some View {
        let across: HorizontalAlignment = f.gravity & 7 == 1 ? .center : f.gravity & 7 == 5 ? .trailing : .leading
        let down: VerticalAlignment = f.gravity & 112 == 48 ? .top : f.gravity & 112 == 80 ? .bottom : .center
        return t.font(.system(size: f.size * k, weight: f.weight)).foregroundStyle(f.color).lineLimit(1).minimumScaleFactor(0.6)
            .multilineTextAlignment(across == .center ? .center : across == .trailing ? .trailing : .leading)
            .frame(width: s.w * k, height: s.h * k, alignment: Alignment(horizontal: across, vertical: down)).offset(x: s.x * k, y: s.y * k)
    }
    private func time(_ pattern: String, _ zone: TimeZone?, _ language: Locale) -> String {
        let f = DateFormatter(); f.locale = language; f.dateFormat = pattern; if let zone { f.timeZone = zone }; return f.string(from: moment.date)
    }
}

private func home(_ n: Int) -> some WidgetConfiguration {
    let k = Kinds.all[n]
    return StaticConfiguration(kind: k.kind, provider: Pictures(kind: k.kind, title: k.name)) { Card(moment: $0) }
        .configurationDisplayName(LocalizedStringKey(k.name)).description(LocalizedStringKey(k.about))
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge, .systemExtraLarge]).contentMarginsDisabled()
}
struct WeatherWidget: Widget { var body: some WidgetConfiguration { home(0) } }
struct ClockWidget: Widget { var body: some WidgetConfiguration { home(1) } }
struct ForecastWidget: Widget { var body: some WidgetConfiguration { home(2) } }
struct OutingWidget: Widget { var body: some WidgetConfiguration { home(3) } }
struct CityWidget: Widget { var body: some WidgetConfiguration { home(4) } }
struct AlertWidget: Widget { var body: some WidgetConfiguration { home(5) } }
struct HourlyWidget: Widget { var body: some WidgetConfiguration { home(6) } }
struct AirWidget: Widget { var body: some WidgetConfiguration { home(7) } }

@main
struct ThinnWidgets: WidgetBundle {
    var body: some Widget { WeatherWidget(); ClockWidget(); ForecastWidget(); OutingWidget(); CityWidget(); AlertWidget(); HourlyWidget(); AirWidget(); LiveWidget() }
}
