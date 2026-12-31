import ThinnShared
import WidgetKit

enum Pats {
    /// Hands the tap to the app and stays until the new picture is there.
    static func send(_ key: String) async {
        await MainActor.run { Start.begin(); Phone.shared.widgetTapped(key: key) }
        try? await Task.sleep(nanoseconds: 2_500_000_000)
        WidgetCenter.shared.reloadAllTimelines()
    }
}
