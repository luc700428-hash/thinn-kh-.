import ActivityKit
import AlarmKit
import SwiftUI
import ThinnShared
import UIKit
import WidgetKit

/// What only Swift can do for the app.
final class Near: NSObject, Side {
    private let ogg = Ogg()
    weak var root: RootController?

    // MARK: widgets
    func reloadWidgets() { WidgetCenter.shared.reloadAllTimelines() }

    // MARK: live activities
    private struct One: Equatable { var kind: String, state: ThinnLive.ContentState, ends: Date, weight: Double }
    private var running: [String: Activity<ThinnLive>] = [:]
    private var shown: [String: One] = [:]
    private var waiting: [String: One] = [:]

    override init() {
        super.init()
        // What an earlier run of the app left: told again soon if it still holds, else it has nothing to say any more.
        for a in Activity<ThinnLive>.activities {
            if a.activityState == .active, (a.content.staleDate ?? .distantPast) > .now { running[a.attributes.id] = a } else { Task { await a.end(nil, dismissalPolicy: .immediate) } }
        }
    }
    func liveAllowed() -> Bool { ActivityAuthorizationInfo().areActivitiesEnabled }
    func live(id: String, kind: String, title: String, text: String, brief: String, part: Double, until: Double, ends: Double, weight: Double, color: Int32, buttons: String, on: Bool) {
        guard on else { waiting[id] = nil; end(id); return }
        let presses = buttons.split(separator: "\n").compactMap { l -> ThinnLive.Press? in
            let p = l.split(separator: "\t", maxSplits: 1); return p.count == 2 ? ThinnLive.Press(n: String(p[0]), words: String(p[1])) : nil
        }
        let state = ThinnLive.ContentState(title: title, text: text, brief: brief, part: part, until: until > 0 ? Date(timeIntervalSince1970: until / 1000) : nil, color: UInt32(bitPattern: color), buttons: presses)
        put(id, One(kind: kind, state: state, ends: Date(timeIntervalSince1970: ends / 1000), weight: weight))
    }
    private func end(_ id: String) {
        shown[id] = nil
        if let a = running.removeValue(forKey: id) { Task { await a.end(nil, dismissalPolicy: .immediate) } }
    }
    private func put(_ id: String, _ o: One) {
        guard o.ends > .now else { end(id); return }
        // The end of a drive moves on with every report of it; that alone is no news.
        if let s = shown[id], s.kind == o.kind, s.state == o.state, o.ends.timeIntervalSince(s.ends) < 60 { return }
        guard liveAllowed() else { return }
        let content = ActivityContent(state: o.state, staleDate: o.ends, relevanceScore: o.weight)
        if let a = running[id], a.attributes.kind == o.kind, a.activityState == .active || a.activityState == .stale {
            shown[id] = o; Task { await a.update(content) }
        } else {
            end(id)
            if UIApplication.shared.applicationState != .background, let a = try? Activity.request(attributes: ThinnLive(id: id, kind: o.kind), content: content) {
                running[id] = a; shown[id] = o; waiting[id] = nil
            } else {
                // One can only be started while the app is in front: it is, the next time the app is, if it still holds then.
                waiting[id] = o
            }
        }
    }
    /// Those whose time is over go; those that could not start in the background do now.
    func cameToFront() {
        for (id, o) in shown where o.ends <= .now { end(id) }
        for (id, a) in running where (a.content.staleDate ?? .distantFuture) <= .now { end(id) }
        let w = waiting; waiting = [:]
        for (id, o) in w { put(id, o) }
    }

    // MARK: alarms
    func alarm(id: String, at: Double, title: String, sound: String, days: String) -> Bool {
        guard #available(iOS 26.0, *) else { return false }
        return Bell.set(id, Date(timeIntervalSince1970: at / 1000), title, sound, days)
    }
    func dropAlarm(id: String) { if #available(iOS 26.0, *) { Bell.drop(id) } }

    // MARK: the window
    private(set) var darkText = true
    private(set) var hidden = false
    func bars(darkText: Bool, hidden: Bool) { self.darkText = darkText; self.hidden = hidden; root?.setNeedsStatusBarAppearanceUpdate(); root?.setNeedsUpdateOfHomeIndicatorAutoHidden() }

    // MARK: what held the app up, for its own diagnostics
    func mainStack() -> String { told(24_000) { ThinnWhereIsIt($0, $1) } }
    func drawNotes() -> String { told(400) { ThinnDrawNotes($0, $1) } }
    func hurry() { pthread_set_qos_class_self_np(QOS_CLASS_USER_INTERACTIVE, 0) }
    private func told(_ room: Int, _ write: (UnsafeMutablePointer<CChar>, Int32) -> Int32) -> String {
        let p = UnsafeMutablePointer<CChar>.allocate(capacity: room); defer { p.deallocate() }
        p[0] = 0; _ = write(p, Int32(room)); return String(cString: p)
    }

    // MARK: sound
    func oggOpen(path: String) -> Int64 { ogg.start(path) }
    func oggChannels(h: Int64) -> Int32 { ogg.channels(h) }
    func oggRate(h: Int64) -> Int32 { ogg.rate(h) }
    func oggFrames(h: Int64) -> Int32 { ogg.frames(h) }
    func oggRead(h: Int64, address: Int64, frames: Int32) -> Int32 { ogg.read(h, address, frames) }
    func oggRewind(h: Int64) { ogg.rewind(h) }
    func oggClose(h: Int64) { ogg.close(h) }
}

/// The system's own alarm, which rings through silence and with the app closed.
@available(iOS 26.0, *)
private enum Bell {
    struct Nothing: AlarmMetadata {}

    /// The same name is always the same alarm.
    private static func uuid(_ name: String) -> UUID {
        var a: UInt64 = 0xcbf29ce484222325, b: UInt64 = 0x84222325cbf29ce4
        for c in name.utf8 { a = (a ^ UInt64(c)) &* 0x100000001b3; b = (b &+ UInt64(c)) &* 0x100000001b3 }
        let bytes = withUnsafeBytes(of: (a, b)) { Array($0) }
        return UUID(uuid: (bytes[0], bytes[1], bytes[2], bytes[3], bytes[4], bytes[5], bytes[6], bytes[7], bytes[8], bytes[9], bytes[10], bytes[11], bytes[12], bytes[13], bytes[14], bytes[15]))
    }
    static func drop(_ name: String) { let id = uuid(name); if AlarmManager.shared.authorizationState == .authorized { try? AlarmManager.shared.cancel(id: id) } }

    static func set(_ name: String, _ at: Date, _ title: String, _ sound: String, _ days: String) -> Bool {
        if AlarmManager.shared.authorizationState == .denied { return false }
        Task {
            if AlarmManager.shared.authorizationState != .authorized {
                guard (try? await AlarmManager.shared.requestAuthorization()) == .authorized else { return }
            }
            let id = uuid(name)
            try? AlarmManager.shared.cancel(id: id)
            let words = LocalizedStringResource(stringLiteral: title)
            let alert: AlarmPresentation.Alert
            if #available(iOS 26.1, *) { alert = AlarmPresentation.Alert(title: words) } else {
                alert = AlarmPresentation.Alert(title: words, stopButton: AlarmButton(text: "OK", textColor: .white, systemImageName: "stop.fill"))
            }
            let look = AlarmAttributes<Nothing>(presentation: AlarmPresentation(alert: alert), metadata: Nothing(), tintColor: Color(red: 0.14, green: 0.45, blue: 0.33))
            var when = Alarm.Schedule.fixed(at)
            let p = days.split(separator: " ")
            if p.count == 3, let hour = Int(p[1]), let minute = Int(p[2]) {
                let week: [Locale.Weekday] = [.monday, .tuesday, .wednesday, .thursday, .friday, .saturday, .sunday]
                let on = p[0].split(separator: ",").compactMap { Int($0) }.filter { (1...7).contains($0) }.map { week[$0 - 1] }
                if !on.isEmpty { when = .relative(Alarm.Schedule.Relative(time: Alarm.Schedule.Relative.Time(hour: hour, minute: minute), repeats: .weekly(on))) }
            }
            let plan = AlarmManager.AlarmConfiguration<Nothing>(countdownDuration: nil, schedule: when, attributes: look, stopIntent: nil, secondaryIntent: nil, sound: .named(sound))
            do { _ = try await AlarmManager.shared.schedule(id: id, configuration: plan) } catch { NSLog("alarm %@", "\(error)") }
        }
        return true
    }
}
