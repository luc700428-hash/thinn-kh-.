import BackgroundTasks
import ThinnShared
import UIKit
import UserNotifications
import WidgetKit

enum Start {
    static let near = Near()
    private static var done = false
    /// Everything the app does before its first page; also when the system wakes it without showing it.
    static func begin() { if done { return }; done = true; Phone.shared.begin(side: near, group: Commons.folder?.path) }
}

/// Frames are drawn on a thread of their own. Should the app ever fall while it is in front, it goes back to drawing on
/// the main thread, for as long as this version is installed.
enum Apart {
    private static let store = UserDefaults.standard
    private static var version: String { (Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String) ?? "" }
    static let on: Bool = {
        if store.bool(forKey: "thinn.front") { store.set(version, forKey: "thinn.single"); store.set(false, forKey: "thinn.front") }
        return store.string(forKey: "thinn.single") != version && ThinnDrawApart()
    }()
    static func front(_ now: Bool) { store.set(now, forKey: "thinn.front") }
}

@main
final class AppDelegate: UIResponder, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    static let refresh = "io.atmos.weather.refresh"
    static let work = "io.atmos.weather.work"

    func application(_ application: UIApplication, didFinishLaunchingWithOptions options: [UIApplication.LaunchOptionsKey: Any]?) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        ThinnWatchThisThread()
        BGTaskScheduler.shared.register(forTaskWithIdentifier: Self.refresh, using: .main) { Self.run($0, 22) }
        BGTaskScheduler.shared.register(forTaskWithIdentifier: Self.work, using: .main) { Self.run($0, 120) }
        Start.begin()
        return true
    }
    func application(_ application: UIApplication, configurationForConnecting session: UISceneSession, options: UIScene.ConnectionOptions) -> UISceneConfiguration {
        let c = UISceneConfiguration(name: "Main", sessionRole: session.role); c.delegateClass = SceneDelegate.self; return c
    }

    // MARK: work while the app is away
    private static func run(_ task: BGTask, _ seconds: Double) {
        plan(); Start.begin()
        var over = false
        let end = { (ok: Bool) in if !over { over = true; task.setTaskCompleted(success: ok) } }
        task.expirationHandler = { DispatchQueue.main.async { end(false) } }
        Phone.shared.catchUp(seconds: seconds) { Homes.refresh(); DispatchQueue.main.asyncAfter(deadline: .now() + 3) { end(true) } }
    }
    static func plan() {
        let next = Phone.shared.nextWork()
        let soon = BGAppRefreshTaskRequest(identifier: refresh)
        soon.earliestBeginDate = Date(timeIntervalSinceNow: next < 0 ? 900 : max(300, min(next, 1800)))
        try? BGTaskScheduler.shared.submit(soon)
        let long = BGProcessingTaskRequest(identifier: work)
        long.requiresNetworkConnectivity = true; long.earliestBeginDate = Date(timeIntervalSinceNow: 3600)
        try? BGTaskScheduler.shared.submit(long)
    }

    // MARK: notices
    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification, withCompletionHandler done: @escaping (UNNotificationPresentationOptions) -> Void) { done([.banner, .list, .sound, .badge]) }
    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse, withCompletionHandler done: @escaping () -> Void) {
        let key = response.notification.request.content.userInfo["k"] as? String, action = response.actionIdentifier
        DispatchQueue.main.async {
            guard let key, action != UNNotificationDismissActionIdentifier else { done(); return }
            let open = action == UNNotificationDefaultActionIdentifier
            Start.begin(); Phone.shared.notice(id: key, action: open ? nil : action)
            // A button that answers without opening the app needs a moment to do so.
            DispatchQueue.main.asyncAfter(deadline: .now() + (open ? 0 : 1.5), execute: done)
        }
    }
}

final class SceneDelegate: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?
    private var leaving = UIBackgroundTaskIdentifier.invalid

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options: UIScene.ConnectionOptions) {
        guard let scene = scene as? UIWindowScene else { return }
        Start.begin()
        let w = UIWindow(windowScene: scene), root = RootController()
        Start.near.root = root; w.rootViewController = root; w.makeKeyAndVisible(); window = w
        open(options.urlContexts)
    }
    func scene(_ scene: UIScene, openURLContexts contexts: Set<UIOpenURLContext>) { open(contexts) }
    private func open(_ contexts: Set<UIOpenURLContext>) { for c in contexts { Phone.shared.opened(url: c.url.absoluteString) } }

    func sceneDidBecomeActive(_ scene: UIScene) { Apart.front(true); Phone.shared.away(level: 3); Start.near.cameToFront() }
    func sceneWillResignActive(_ scene: UIScene) { Apart.front(false); Phone.shared.away(level: 2) }
    func sceneWillEnterForeground(_ scene: UIScene) { Phone.shared.away(level: 2) }
    func sceneDidEnterBackground(_ scene: UIScene) {
        Phone.shared.away(level: 1); AppDelegate.plan()
        let app = UIApplication.shared
        let over = { [weak self] in guard let self, self.leaving != .invalid else { return }; app.endBackgroundTask(self.leaving); self.leaving = .invalid }
        leaving = app.beginBackgroundTask(expirationHandler: over)
        Homes.refresh()
        Phone.shared.prepareWidgets { WidgetCenter.shared.reloadAllTimelines(); DispatchQueue.main.asyncAfter(deadline: .now() + 2, execute: over) }
    }
}

/// Holds the app's one page and what the system asks a window about.
final class RootController: UIViewController {
    private let page = Phone.shared.page(apart: Apart.on)

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor(named: "LaunchColor")
        addChild(page); page.view.frame = view.bounds; page.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(page.view); page.didMove(toParent: self)
    }
    override func viewSafeAreaInsetsDidChange() { super.viewSafeAreaInsetsDidChange(); Phone.shared.top(points: Double(view.safeAreaInsets.top)) }
    override var preferredStatusBarStyle: UIStatusBarStyle { Start.near.darkText ? .darkContent : .lightContent }
    override var prefersStatusBarHidden: Bool { Start.near.hidden }
    override var prefersHomeIndicatorAutoHidden: Bool { Start.near.hidden }
    override var preferredStatusBarUpdateAnimation: UIStatusBarAnimation { .fade }
    override var childForStatusBarStyle: UIViewController? { nil }
    override var childForStatusBarHidden: UIViewController? { nil }
    override var childForHomeIndicatorAutoHidden: UIViewController? { nil }
    override var supportedInterfaceOrientations: UIInterfaceOrientationMask { UIDevice.current.userInterfaceIdiom == .pad ? .all : .allButUpsideDown }
}

/// Tells the app which widgets are on the home screen, and how large they are there.
enum Homes {
    private static let families: [WidgetFamily] = [.systemSmall, .systemMedium, .systemLarge, .systemExtraLarge]

    static func refresh() {
        WidgetCenter.shared.getCurrentConfigurations { result in
            let on = (try? result.get()) ?? []
            DispatchQueue.main.async {
                guard let folder = Commons.folder else { return }
                var lines = Set<String>()
                for w in on { if let f = families.firstIndex(of: w.family) { lines.insert(line(w.kind, f, folder)) } }
                write(lines.sorted(), folder, "placed.txt")
                var all: [String] = []
                for k in Kinds.all { for f in 0..<(UIDevice.current.userInterfaceIdiom == .pad ? 4 : 3) { all.append(line(k.kind, f, folder)) } }
                write(all, folder, "all.txt")
                Phone.shared.widgetsChanged()
            }
        }
    }
    private static func write(_ lines: [String], _ folder: URL, _ name: String) { try? lines.joined(separator: "\n").write(to: folder.appendingPathComponent(name), atomically: true, encoding: .utf8) }
    private static func line(_ kind: String, _ f: Int, _ folder: URL) -> String { let s = size(f, folder); return "\(Kinds.id(kind, f))\t\(kind)\t\(Int(s.width))\t\(Int(s.height))" }

    /// What the widget itself has measured; before that, what Apple lists for this screen.
    private static func size(_ f: Int, _ folder: URL) -> CGSize {
        if let t = try? String(contentsOf: folder.appendingPathComponent("size-\(f).txt"), encoding: .utf8) {
            let n = t.split(separator: " ").compactMap { Double($0) }
            if n.count == 2, n[0] > 50, n[1] > 50 { return CGSize(width: n[0], height: n[1]) }
        }
        let b = UIScreen.main.bounds, short = min(b.width, b.height), long = max(b.width, b.height)
        let s: (CGFloat, CGFloat, CGFloat, CGFloat)
        if UIDevice.current.userInterfaceIdiom == .pad {
            switch long { case 1300...: s = (170, 378.5, 378.5, 795); case 1190...: s = (155, 342, 342, 715.5); case 1110...: s = (150, 327.5, 327.5, 682); case 1075...: s = (146, 320.5, 320.5, 669); default: s = (141, 305.5, 305.5, 634.5) }
            return [CGSize(width: s.0, height: s.0), CGSize(width: s.1, height: s.0), CGSize(width: s.1, height: s.2), CGSize(width: s.3, height: s.2)][f]
        }
        switch short { case 428...: s = (170, 364, 382, 0); case 414...: s = long > 800 ? (169, 360, 379, 0) : (157, 348, 357, 0); case 390...: s = (158, 338, 354, 0); case 375...: s = long > 700 ? (155, 329, 345, 0) : (148, 321, 324, 0); case 360...: s = (155, 329, 345, 0); default: s = (141, 292, 311, 0) }
        return [CGSize(width: s.0, height: s.0), CGSize(width: s.1, height: s.0), CGSize(width: s.1, height: s.2), CGSize(width: s.1, height: s.2)][f]
    }
}
