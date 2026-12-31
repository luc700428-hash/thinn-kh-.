import Foundation

/// The folder the app and its widgets share. Tools that sign an app again (AltStore, SideStore, Sideloadly) may give the
/// group another name, so it is looked up where they leave it.
enum Commons {
    static let folder: URL? = {
        var names = Bundle.main.object(forInfoDictionaryKey: "ALTAppGroups") as? [String] ?? []
        names += signed()
        if let own = Bundle.main.object(forInfoDictionaryKey: "ThinnGroup") as? String { names.append(own) }
        for name in names where !name.isEmpty {
            if let url = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: name) { return url }
        }
        return nil
    }()

    private static func signed() -> [String] {
        guard let url = Bundle.main.url(forResource: "embedded", withExtension: "mobileprovision"), let data = try? Data(contentsOf: url),
              let from = data.range(of: Data("<?xml".utf8)), let to = data.range(of: Data("</plist>".utf8), in: from.lowerBound..<data.endIndex),
              let plist = try? PropertyListSerialization.propertyList(from: data.subdata(in: from.lowerBound..<to.upperBound), options: [], format: nil) as? [String: Any],
              let rights = plist["Entitlements"] as? [String: Any] else { return [] }
        return rights["com.apple.security.application-groups"] as? [String] ?? []
    }
}

/// The widgets, in the order their numbers are made from; each kind is the name of the class that draws it.
enum Kinds {
    static let all: [(kind: String, name: String, about: String)] = [
        ("io.atmos.weather.widgets.WeatherBuddyWidgetReceiver", "widget_buddy_description", "widget_buddy_description"),
        ("io.atmos.weather.widgets.BuddyClockWidgetReceiver", "widget_buddy_clock_name", "widget_buddy_clock_description"),
        ("io.atmos.weather.widgets.BuddyForecastWidgetReceiver", "widget_buddy_forecast_name", "widget_buddy_forecast_description"),
        ("io.atmos.weather.widgets.BuddyOutingWidgetReceiver", "widget_buddy_outing_name", "widget_buddy_outing_description"),
        ("io.atmos.weather.widgets.ThinnCityWidgetReceiver", "widget_city_name", "widget_city_description"),
        ("io.atmos.weather.widgets.ThinnAlertWidgetReceiver", "widget_alert_name", "widget_alert_description"),
        ("io.atmos.weather.widgets.ThinnHourlyWidgetReceiver", "widget_hourly_name", "widget_hourly_description"),
        ("io.atmos.weather.widgets.ThinnAirWidgetReceiver", "widget_air_name", "widget_air_description"),
    ]
    /// size: 0 small, 1 medium, 2 large, 3 extra large.
    static func id(_ kind: String, _ size: Int) -> Int { ((all.firstIndex { $0.kind == kind } ?? 0) + 1) * 10 + size }
}
