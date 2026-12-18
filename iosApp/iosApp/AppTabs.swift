import ComposeApp
import SwiftUI
import UIKit

/// The bottom bar's tabs (M4-M8; since M3-M6a Home · Map · My trips · Profile: Alerts moved to a bell in Home's top bar,
/// which is Compose; since MV-M1 Home · Map · Hosts · My trips · Profile), as Swift names them. The cases must stay in
/// `AppTab.entries` order: the shared code sends the titles by index. A selection stored by an older build as "alerts" restores as Home. The order, and everything about what a tab
/// shows, is the shared code's (`AppTab` in composeApp); this only maps each one to its bar icon and a
/// stable string for the stored selection.
enum SeeroTab: String, CaseIterable {
    case home, map, hosts, mytrips, profile

    var kotlin: AppTab {
        switch self {
        case .home: return .home
        case .map: return .map
        case .hosts: return .hosts
        case .mytrips: return .mytrips
        case .profile: return .profile
        }
    }

    init(_ tab: AppTab) {
        switch tab {
        case .map: self = .map
        case .hosts: self = .hosts
        case .mytrips: self = .mytrips
        case .profile: self = .profile
        default: self = .home
        }
    }

    /// The bar's icons: Solar's linear set, bold when selected, the same images as the Android bar (`ic_tab_*` in
    /// core:designsystem; Dec 2026, replacing SF Symbols so both bars match). Template images in Assets.xcassets, kept as
    /// vectors, so the bar tints them as it did the symbols. Solar by 480 Design, CC BY 4.0.
    var symbol: String {
        switch self {
        case .home: return "tab_home"
        case .map: return "tab_map"
        case .hosts: return "tab_hosts"
        case .mytrips: return "tab_my_trips"
        case .profile: return "tab_profile"
        }
    }

    /// Selected: the bold form, as on Android.
    var selectedSymbol: String { symbol + "_filled" }

    /// The order the shared code sends titles in (`AppTab.entries`).
    var index: Int { SeeroTab.allCases.firstIndex(of: self) ?? 0 }
}

/// What the SwiftUI `TabView` shows, driven by the shared code through `AppTabBar` (M4-M8). Swift
/// decides nothing here beyond remembering the selected tab across launches: labels, language and
/// direction, each tab's colour, when the bar hides (a pushed screen) and programmatic tab switches all come from Kotlin.
/// The shared code calls it on the main thread.
final class TabBarModel: NSObject, ObservableObject, AppTabBar {
    static let shared = TabBarModel()

    /// Where the selected tab is kept, so a relaunch after the system ended the app in the background
    /// comes back on the same tab. The language is kept by the shared code (DataStore).
    private static let selectedKey = "seero.selectedTab"

    @Published private(set) var selected: SeeroTab
    /// Empty until a Compose root has reported them; the bar stays hidden until then.
    @Published private(set) var titles: [String] = []
    @Published private(set) var languageTag = "ar"
    @Published private(set) var rightToLeft = true
    /// What VoiceOver says for each tab: its name, with the unread count inside (handoff §1).
    @Published private(set) var spokenLabels: [String] = []
    /// Each tab's badge ("3", "9+"), "" for none. None since M3-M6a: the unread count is on Home's bell.
    @Published private(set) var badges: [String] = []
    /// Profile → Appearance (M3-M0b): light (the default), dark, or nil to follow the phone. The whole
    /// window takes it, so the bar and every tab's Compose root agree.
    @Published private(set) var colorScheme: ColorScheme? = .light
    /// The selected tab's colour, from the shared theme. Nil: the system accent.
    @Published private(set) var selectedTintColor: UIColor?
    /// Home starts on splash, which is not a tab root.
    @Published private(set) var hiddenOn: Set<SeeroTab> = [.home]
    /// The selected tab's full-screen photo and video viewer is open (MV-M3): no status bar or home indicator meanwhile.
    /// The tab bar is already hidden for that tab through `hiddenOn` (MV-M8).
    @Published private(set) var fullScreen = false

    private override init() {
        let stored = UserDefaults.standard.string(forKey: Self.selectedKey)
        selected = stored.flatMap(SeeroTab.init(rawValue:)) ?? .home
        super.init()
    }

    func title(_ tab: SeeroTab) -> String { titles.indices.contains(tab.index) ? titles[tab.index] : "" }

    /// The tab's icon. Selected: the filled symbol as a template, which the bar tints with the tab's
    /// colour. Not selected: the outlined symbol already drawn in the muted colour (`.alwaysOriginal`),
    /// because the iOS 26 glass bar keeps its own near-black for unselected template icons whatever
    /// `unselectedItemTintColor` or the item appearance's `iconColor` say (M4-M8 review #10); the
    /// label does take the appearance's colour.
    func icon(_ tab: SeeroTab) -> Image {
        if tab == selected { return Image(tab.selectedSymbol).renderingMode(.template) }
        guard let muted = unselectedTint,
              let image = UIImage(named: tab.symbol)?.withTintColor(muted, renderingMode: .alwaysOriginal)
        else { return Image(tab.symbol).renderingMode(.template) }
        return Image(uiImage: image)
    }

    /// The bar's accent for the selected item (one colour for every tab since M3-M0b, as on Android).
    var selectedTint: Color? { selectedTintColor.map { Color(uiColor: $0) } }

    /// The tab's badge, or nil for none (SwiftUI draws no badge for nil).
    func badge(_ tab: SeeroTab) -> Text? {
        guard badges.indices.contains(tab.index), !badges[tab.index].isEmpty else { return nil }
        return Text(badges[tab.index])
    }

    /// The label VoiceOver reads for [tab]: the badge is not read on its own (handoff §1).
    func spokenLabel(_ tab: SeeroTab) -> String {
        spokenLabels.indices.contains(tab.index) ? spokenLabels[tab.index] : title(tab)
    }

    /// Whether the bar is hidden: the selected tab's answer, which every tab's content carries alike (MV-M8). There is
    /// one UITabBar, and SwiftUI may apply a `.toolbar(_:for: .tabBar)` change from a tab not on screen to it as well:
    /// with a value per tab, the viewer closing (which flipped every tab's value) showed the bar over a trip page.
    var isBarHidden: Bool { titles.isEmpty || hiddenOn.contains(selected) }

    /// The `TabView`'s selection. Its setter also runs for a tap on the tab already selected, which is
    /// how a re-tap reaches the shared code (back to the tab's root, or to the top of its list).
    var selection: Binding<SeeroTab> {
        Binding(
            get: { self.selected },
            set: { tapped in
                self.show(tapped)
                MainViewControllerKt.onTabTapped(tab: tapped.kotlin)
            }
        )
    }

    /// A link from outside opens in the Home tab's stack. The shared code switches to Home too; doing it
    /// here as well means Home's root exists to open it even when another tab was restored at launch.
    func showHomeForLink() { show(.home) }

    private func show(_ tab: SeeroTab) {
        guard tab != selected else { return }
        selected = tab
        UserDefaults.standard.set(tab.rawValue, forKey: Self.selectedKey)
    }

    // MARK: AppTabBar (called by the shared code)

    func showContent(
        languageTag: String,
        rightToLeft: Bool,
        titles: [String],
        spokenLabels: [String],
        badges: [String],
        selectedTint: UIColor,
        unselectedTint: UIColor
    ) {
        // The tabs not selected, muted (as on Android). Their icons are drawn already muted (`icon(_:)`);
        // their labels take the colour from the bar's item appearance. SwiftUI's TabView has no modifier
        // for that, and its UITabBar exists before this first call (hiding the bar does not delay it), so
        // the live bar is set (M4-M8 review #1).
        if self.unselectedTint != unselectedTint {
            self.unselectedTint = unselectedTint
            Self.muteLabels(unselectedTint)
        }
        if self.languageTag != languageTag { self.languageTag = languageTag }
        if self.rightToLeft != rightToLeft { self.rightToLeft = rightToLeft }
        if self.titles != titles { self.titles = titles }
        if self.spokenLabels != spokenLabels { self.spokenLabels = spokenLabels }
        if self.badges != badges { self.badges = badges }
        if self.selectedTintColor != selectedTint { self.selectedTintColor = selectedTint }
    }

    func selectTab(tab: AppTab) { show(SeeroTab(tab)) }

    /// Profile → Appearance (M3-M0b). Called with the stored value before any tab draws, then on each pick.
    /// SwiftUI's `preferredColorScheme` alone may keep the window's last forced style when it goes back
    /// to nil, so the windows' own `overrideUserInterfaceStyle` is set as well, `.unspecified` for "Same
    /// as phone" (M3-M0b review R4-5): every tab's Compose root reads its trait collection from it.
    func applyAppearance(appearance: String) {
        let scheme: ColorScheme? = appearance == "dark" ? .dark : appearance == "light" ? .light : nil
        if colorScheme != scheme { colorScheme = scheme }
        Self.applyWindowStyle(scheme)
    }

    /// The window style for [scheme]; also run when the window first appears (the first call comes
    /// before SwiftUI has made it).
    static func applyWindowStyle(_ scheme: ColorScheme?) {
        let style: UIUserInterfaceStyle = scheme == .dark ? .dark : scheme == .light ? .light : .unspecified
        UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .flatMap(\.windows)
            .forEach { $0.overrideUserInterfaceStyle = style }
    }

    /// The muted colour of the tabs not selected (the shared theme's onSurfaceVariant).
    @Published private(set) var unselectedTint: UIColor?

    /// Every tab bar on screen gets [color] for the labels of its unselected items. Labels only: the
    /// iOS 26 glass bar ignores `unselectedItemTintColor` and the appearance's `iconColor` for icons,
    /// which is why `icon(_:)` draws them muted itself (M4-M8 review #10, #12).
    private static func muteLabels(_ color: UIColor) {
        let windows = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.flatMap(\.windows)
        windows.flatMap { tabBars(in: $0) }.forEach { bar in
            let appearance = bar.standardAppearance.copy()
            for layout in [appearance.stackedLayoutAppearance, appearance.inlineLayoutAppearance, appearance.compactInlineLayoutAppearance] {
                layout.normal.titleTextAttributes = [.foregroundColor: color]
            }
            bar.standardAppearance = appearance
            bar.scrollEdgeAppearance = appearance
        }
    }

    private static func tabBars(in view: UIView) -> [UITabBar] {
        (view as? UITabBar).map { [$0] } ?? view.subviews.flatMap { tabBars(in: $0) }
    }

    func setBarHidden(tab: AppTab, hidden: Bool) {
        let swiftTab = SeeroTab(tab)
        if hidden { hiddenOn.insert(swiftTab) } else { hiddenOn.remove(swiftTab) }
    }

    func setFullScreen(fullScreen: Bool) {
        self.fullScreen = fullScreen
        // The viewer is watched sideways too (M6-M5): the same signal as the status bar's.
        ViewerRotation.update(allowed: fullScreen)
    }
}

/// The app is portrait-only on iPhone (M6-M5, user 2026-11-18), except while the selected tab's full-screen photo and
/// video viewer is open (closing fade included, `TabBarModel.fullScreen`): then the phone may turn it sideways, and
/// closing puts it back upright. The app delegate answers `orientations`, which takes the place of the Info.plist's
/// portrait-only list at run time; the plist keeps the launch upright.
enum ViewerRotation {
    /// Portrait, or any way but upside down (the iPhone's own rule for apps) while the viewer is open.
    private(set) static var orientations: UIInterfaceOrientationMask = .portrait

    static func update(allowed: Bool) {
        let mask: UIInterfaceOrientationMask = allowed ? .allButUpsideDown : .portrait
        guard mask != orientations else { return }
        orientations = mask
        for scene in UIApplication.shared.connectedScenes.compactMap({ $0 as? UIWindowScene }) {
            // Asks the window again: a phone already held sideways turns the viewer at once.
            scene.windows.forEach { $0.rootViewController?.setNeedsUpdateOfSupportedInterfaceOrientations() }
            // Closing while sideways: back upright now, not at the next turn of the phone.
            if !allowed {
                scene.requestGeometryUpdate(.iOS(interfaceOrientations: .portrait)) { error in
                    NSLog("ViewerRotation: portrait refused: %@", error.localizedDescription)
                }
            }
        }
    }
}

/// One tab's Compose root: its own NavHost over the one Koin graph (`startApp` ran at launch).
struct TabRoot: UIViewControllerRepresentable {
    let tab: SeeroTab

    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.TabViewController(tab: tab.kotlin)
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

/// iOS 26: the Liquid Glass bar shrinks while content scrolls down. SwiftUI only sees scrolling in its
/// own scroll views; the tabs' content is Compose (no UIScrollView), so in practice the bar stays full
/// size. Kept so it applies as soon as SwiftUI can observe the scroll.
struct MinimizesOnScroll: ViewModifier {
    func body(content: Content) -> some View {
        if #available(iOS 26.0, *) {
            content.tabBarMinimizeBehavior(.onScrollDown)
        } else {
            content
        }
    }
}
