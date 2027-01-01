import AppIntents
import Foundation
import ThinnShared

/// What Siri can be asked. She answers in her own voice, without the app coming to the front.
private func answer(_ kind: String) async -> IntentDialog {
    let words: String = await withCheckedContinuation { c in
        DispatchQueue.main.async { Start.begin(); Phone.shared.say(kind: kind) { c.resume(returning: $0) } }
    }
    return IntentDialog(stringLiteral: words)
}

struct WeatherNow: AppIntent {
    static var title: LocalizedStringResource = "Weather now"
    func perform() async throws -> some IntentResult & ProvidesDialog { .result(dialog: await answer("weather")) }
}
struct RainSoon: AppIntent {
    static var title: LocalizedStringResource = "Rain"
    func perform() async throws -> some IntentResult & ProvidesDialog { .result(dialog: await answer("rain")) }
}
struct WhatToBring: AppIntent {
    static var title: LocalizedStringResource = "What to bring"
    func perform() async throws -> some IntentResult & ProvidesDialog { .result(dialog: await answer("bring")) }
}
struct AirNow: AppIntent {
    static var title: LocalizedStringResource = "Air quality"
    func perform() async throws -> some IntentResult & ProvidesDialog { .result(dialog: await answer("air")) }
}
struct WarningsNow: AppIntent {
    static var title: LocalizedStringResource = "Warnings"
    func perform() async throws -> some IntentResult & ProvidesDialog { .result(dialog: await answer("warning")) }
}
struct LastQuake: AppIntent {
    static var title: LocalizedStringResource = "Latest earthquake"
    func perform() async throws -> some IntentResult & ProvidesDialog { .result(dialog: await answer("quake")) }
}

enum PageChoice: String, AppEnum {
    case quake = "tab:quake", radar, satellite, typhoon, alarm, driving
    static var typeDisplayRepresentation: TypeDisplayRepresentation = "Page"
    static var caseDisplayRepresentations: [PageChoice: DisplayRepresentation] = [
        .quake: "Earthquakes", .radar: "Rain radar", .satellite: "Satellite", .typhoon: "Typhoons", .alarm: "Alarms", .driving: "Driving mode",
    ]
}
struct OpenPage: AppIntent {
    static var title: LocalizedStringResource = "Open a page"
    static var openAppWhenRun = true
    @Parameter(title: "Page") var page: PageChoice
    init() {}
    @MainActor func perform() async throws -> some IntentResult { Start.begin(); Phone.shared.show(page: page.rawValue); return .result() }
}

struct Spoken: AppShortcutsProvider {
    static var appShortcuts: [AppShortcut] {
        AppShortcut(intent: WeatherNow(), phrases: ["Weather in \(.applicationName)", "What is the weather like in \(.applicationName)"], shortTitle: "Weather now", systemImageName: "cloud.sun.fill")
        AppShortcut(intent: RainSoon(), phrases: ["Will it rain in \(.applicationName)", "Do I need an umbrella in \(.applicationName)"], shortTitle: "Rain", systemImageName: "cloud.rain.fill")
        AppShortcut(intent: WhatToBring(), phrases: ["What to bring in \(.applicationName)"], shortTitle: "What to bring", systemImageName: "umbrella.fill")
        AppShortcut(intent: AirNow(), phrases: ["Air quality in \(.applicationName)"], shortTitle: "Air quality", systemImageName: "aqi.medium")
        AppShortcut(intent: WarningsNow(), phrases: ["Warnings in \(.applicationName)"], shortTitle: "Warnings", systemImageName: "exclamationmark.triangle.fill")
        AppShortcut(intent: LastQuake(), phrases: ["Latest earthquake in \(.applicationName)"], shortTitle: "Latest earthquake", systemImageName: "waveform.path.ecg")
        AppShortcut(intent: OpenPage(), phrases: ["Open \(\.$page) in \(.applicationName)"], shortTitle: "Open a page", systemImageName: "square.grid.2x2.fill")
    }
}
