import ActivityKit
import Foundation

/// What is going on right now, on the lock screen and in the Dynamic Island.
struct ThinnLive: ActivityAttributes {
    struct Press: Codable, Hashable {
        /// Which of the notice's buttons this is.
        var n: String
        var words: String
    }
    struct ContentState: Codable, Hashable {
        var title: String
        var text: String
        /// A few characters for the island.
        var brief: String
        /// 0…1, or below 0 when there is no progress to show.
        var part: Double
        /// Counts down to this moment when it is there.
        var until: Date?
        /// 0xAARRGGBB; 0 is the kind's own colour.
        var color: UInt32
        var buttons: [Press]
    }
    var id: String
    /// quake, clock, drive, rain, rule, warning or weather: the sign it wears.
    var kind: String
}
