import AppIntents
import Foundation

/// A tap on something in a widget that answers without opening the app. As a live-activity intent it runs in the app itself.
struct PatIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "thinn-khì"
    static var isDiscoverable: Bool { false }
    @Parameter(title: "key") var key: String
    init() { key = "" }
    init(_ key: String) { self.key = key }

    func perform() async throws -> some IntentResult {
        #if THINN_APP
        await Pats.send(key)
        #endif
        return .result()
    }
}
