import ActivityKit
import Foundation

/// What is going on right now, on the lock screen and in the Dynamic Island.
struct ThinnLive: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        var title: String
        var text: String
        /// A few characters for the island.
        var brief: String
        /// 0…1, or below 0 when there is no progress to show.
        var part: Double
        /// Counts down to this moment when it is there.
        var until: Date?
        /// 0xAARRGGBB; 0 is the app's own green.
        var color: UInt32
    }
    var id: String
}
