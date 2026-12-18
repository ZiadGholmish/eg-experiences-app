import XCTest

/// Scripted scrolls for MV-M16 (smooth scrolling) and M3-M18 (heat): each test opens one list (Home, a trip page, My
/// trips, Hosts, host mode's Departures, a manifest and Earnings) and flings it down and back up at a fixed speed, so
/// two builds, or a build before and after a change, scroll the same way while something outside measures them:
/// Instruments' Animation Hitches on a phone, the app's frame probe (opt-in, `TEST_RUNNER_SEERO_UITEST_FRAME_PROBE=1`)
/// on the simulator. In its own scheme, `iosAppScrollTests`, so the app's Test action needs no api. Not part of any gate: it needs the Local app against a local api with data, and it reads no text, because the tab bar is
/// the only native UI and the Compose content is reached by position or test tag. README → "Measuring scrolling".
final class ScrollHitchTests: XCTestCase {
    override func setUp() {
        continueAfterFailure = false
    }

    /// Home's sections (carousel, rows, the trip list) from the top.
    func testHomeScroll() throws {
        let app = launch()
        selectTab(app, SeeroTabIndex.home)
        // A trip card's like button comes with Home's first page: not the skeleton, not an error. (The carousel's tag
        // does not reach the accessibility tree: its collection semantics replace it.)
        requireLoaded(app, app.descendants(matching: .any)["seero_like_button"].firstMatch, "Home")
        measureFlings(app)
    }

    /// The first trip on Home opened: its hero, then the day, dates, host and reviews.
    func testTripPageScroll() throws {
        let app = launch()
        selectTab(app, SeeroTabIndex.home)
        // The first card of Home's first row, under the carousel: the middle of the screen is on it in either direction.
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.55)).tap()
        settle()
        measureFlings(app)
    }

    /// My trips (the signed-in traveller's bookings and waiting lists).
    func testMyTripsScroll() throws {
        let app = launch()
        selectTab(app, SeeroTabIndex.myTrips)
        if app.descendants(matching: .any)["mytrips_sign_in"].firstMatch.exists {
            throw XCTSkip("My trips is signed out: nothing to scroll.")
        }
        // The list itself is there signed in or out, empty or not: wait for a few of its rows (each one is a button).
        let rows = app.descendants(matching: .any)["mytrips_list"].firstMatch.buttons
        let loaded = NSPredicate(format: "count >= %d", MY_TRIPS_MIN_ROWS)
        if XCTWaiter.wait(for: [expectation(for: loaded, evaluatedWith: rows)], timeout: WAIT_SECONDS) != .completed {
            attach(app, "My trips not loaded")
            XCTFail("My trips shows fewer than \(MY_TRIPS_MIN_ROWS) rows: does the account have trips?")
        }
        measureFlings(app)
    }

    /// The Hosts tab's directory.
    func testHostsScroll() throws {
        let app = launch()
        selectTab(app, SeeroTabIndex.hosts)
        // "7 hosts" (Western digits in both languages) is shown only once the directory's first page is in.
        let count = app.staticTexts.matching(NSPredicate(format: "label MATCHES %@", "^[0-9]+ .*")).firstMatch
        requireLoaded(app, count, "Hosts")
        measureFlings(app)
    }

    /// Host mode's Departures (see [openHostMode] for the account).
    func testHostDeparturesScroll() throws {
        let app = launch()
        try openHostMode(app)
        measureFlings(app)
    }

    /// One departure's manifest: the row whose label starts with [HOST_MANIFEST_DAY] (its whole day label, e.g.
    /// "Fri 20 Nov"), else the list's first row.
    func testHostManifestScroll() throws {
        let app = launch()
        try openHostMode(app)
        let rows = app.descendants(matching: .any).matching(NSPredicate(format: "identifier BEGINSWITH 'host_departure_'"))
        let dated = rows.matching(NSPredicate(format: "label BEGINSWITH %@", HOST_MANIFEST_DAY)).firstMatch
        let row = !HOST_MANIFEST_DAY.isEmpty && dated.exists ? dated : rows.firstMatch
        XCTAssertTrue(row.waitForExistence(timeout: WAIT_SECONDS), "no departure row")
        row.tap()
        settle()
        attach(app, "manifest")
        measureFlings(app)
    }

    /// Host mode's Earnings: the balance and the commission are on screen, then the statement and the payouts scroll.
    func testHostEarningsScroll() throws {
        let app = launch()
        try openHostMode(app)
        app.descendants(matching: .any)["host_tab_earnings"].firstMatch.tap()
        settle()
        XCTAssertTrue(app.descendants(matching: .any)["host_balance"].firstMatch.waitForExistence(timeout: WAIT_SECONDS), "no balance")
        XCTAssertTrue(app.descendants(matching: .any)["host_commission"].firstMatch.exists, "no commission")
        attach(app, "earnings")
        measureFlings(app)
    }

    /// Not a measurement: a screenshot and the accessibility tree of every tab, to place the scripted taps.
    func testScreens() throws {
        let app = launch()
        attach(app, "launch")
        for index in 0..<app.tabBars.buttons.count {
            selectTab(app, index)
            attach(app, "tab \(index)")
        }
    }

    /// Not a measurement: signs the simulator in (the Local build's fake sign-in) so My trips has a traveller.
    func testSignIn() throws {
        let app = launch()
        selectTab(app, SeeroTabIndex.profile)
        app.buttons.matching(NSPredicate(format: "label CONTAINS 'Apple'")).firstMatch.tap()
        sleep(LAUNCH_SETTLE_SECONDS)
        attach(app, "signed in")
    }

    // MARK: - Helpers

    private func attach(_ app: XCUIApplication, _ name: String) {
        let shot = XCTAttachment(screenshot: app.screenshot())
        shot.name = name
        shot.lifetime = .keepAlways
        add(shot)
        let tree = XCTAttachment(string: app.debugDescription)
        tree.name = name + " tree"
        tree.lifetime = .keepAlways
        add(tree)
    }


    private func launch() -> XCUIApplication {
        let app = XCUIApplication()
        // The app's own frame-time log (Debug and LocalOptimized builds), only when asked for with
        // `TEST_RUNNER_SEERO_UITEST_FRAME_PROBE=1`: Instruments' hitches do not run on the simulator, and on a phone the
        // probe's 120 Hz display link would itself cost frames and power (M3-M18 measures an idle screen's cost).
        if ProcessInfo.processInfo.environment["SEERO_UITEST_FRAME_PROBE"] == "1" {
            app.launchEnvironment["SEERO_DEBUG_FRAME_PROBE"] = "1"
        }
        if ProcessInfo.processInfo.environment["SEERO_UITEST_ATTACH"] == "1" {
            // Over a wireless connection to a phone, XCUITest could not launch the app ("Failed to get launch
            // progress", Xcode 26 / iOS 27). With `TEST_RUNNER_SEERO_UITEST_ATTACH=1 xcodebuild …` the test waits for the
            // app to be started from outside (`xcrun devicectl device process launch`, after xcodebuild has installed
            // it), which also lets Instruments attach to it first.
            XCTAssertTrue(app.wait(for: .runningForeground, timeout: ATTACH_WAIT_SECONDS), "the app was not started")
            sleep(ATTACH_SETTLE_SECONDS)
        } else {
            app.launch()
        }
        // Home's first page and the photos of the first screen.
        sleep(LAUNCH_SETTLE_SECONDS)
        return app
    }

    /// Profile → "I'm a host"; signs in with [HOST_EMAIL] when host mode asks. Fails rather than choosing
    /// a new password if the account wants one.
    private func openHostMode(_ app: XCUIApplication) throws {
        let any = app.descendants(matching: .any)
        if !any["host_tab_departures"].firstMatch.exists {
            selectTab(app, SeeroTabIndex.profile)
            let row = any["profile_host_mode"].firstMatch
            if !row.exists { app.swipeUp() }
            row.tap()
            settle()
        }
        let email = any["host_sign_in_email"].firstMatch
        if email.waitForExistence(timeout: WAIT_SECONDS) {
            if HOST_EMAIL.isEmpty || HOST_PASSWORD.isEmpty {
                throw XCTSkip("No host account given (TEST_RUNNER_SEERO_UITEST_HOST_EMAIL / _PASSWORD).")
            }
            email.tap()
            email.typeText(HOST_EMAIL)
            let password = any["host_sign_in_password"].firstMatch
            password.tap()
            // The keyboard's Done signs in (the field's ImeAction): the Sign in button sits under the keyboard, where a tap
            // would land on a key.
            password.typeText(HOST_PASSWORD + "\n")
            settle()
            if any["host_change_new"].firstMatch.waitForExistence(timeout: WAIT_SECONDS) {
                attach(app, "host password change")
                throw XCTSkip("The host account asks for a new password; not changed by a test.")
            }
        }
        XCTAssertTrue(any["host_tab_departures"].firstMatch.waitForExistence(timeout: WAIT_SECONDS), "host mode did not open")
        attach(app, "host mode")
    }

    /// Fails the test when [element] (something only a loaded list shows) does not come, so a run never measures a
    /// skeleton or an error page.
    private func requireLoaded(_ app: XCUIApplication, _ element: XCUIElement, _ screen: String) {
        if !element.waitForExistence(timeout: WAIT_SECONDS) {
            attach(app, "\(screen) not loaded")
            XCTFail("\(screen) did not load: is the local api up, with data?")
        }
    }

    private func selectTab(_ app: XCUIApplication, _ index: Int) {
        app.tabBars.buttons.element(boundBy: index).tap()
        settle()
        // A re-tap scrolls a tab's list to its top, so every run starts from the same place.
        app.tabBars.buttons.element(boundBy: index).tap()
        settle()
    }

    /// [FLINGS] flings down then as many back up, [ITERATIONS] times. Measured from outside: `XCTHitchMetric` reported
    /// no hitch at all even on a Debug build on the iPhone (it does not see Compose's Metal layer) and nothing on the
    /// simulator, so the numbers come from Instruments' Animation Hitches on a phone and the app's frame probe on the
    /// simulator.
    private func measureFlings(_ app: XCUIApplication) {
        for _ in 0..<ITERATIONS { flingDownAndUp(app) }
    }

    private func flingDownAndUp(_ app: XCUIApplication) {
        for _ in 0..<FLINGS {
            fling(app, from: 0.80, to: 0.25)
        }
        settle()
        for _ in 0..<FLINGS {
            fling(app, from: 0.25, to: 0.80)
        }
        settle()
    }

    /// A finger-up-while-moving swipe, so the list keeps going on its own (a fling), at a fixed speed.
    private func fling(_ app: XCUIApplication, from: CGFloat, to: CGFloat) {
        let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: from))
        let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: to))
        start.press(forDuration: PRESS_SECONDS, thenDragTo: end, withVelocity: FLING_POINTS_PER_SECOND, thenHoldForDuration: 0)
    }

    private func settle() {
        Thread.sleep(forTimeInterval: SETTLE_SECONDS)
    }
}

/// The tab bar's buttons in the order XCUITest lists them (`AppTab`'s order: Home, Map, Hosts, My trips, Profile).
private enum SeeroTabIndex {
    static let home = 0
    static let hosts = 2
    static let myTrips = 3
    static let profile = 4
}

/// The host account host mode signs in with: a local api's own, never committed. Given to the test runner as
/// `TEST_RUNNER_SEERO_UITEST_HOST_EMAIL=… TEST_RUNNER_SEERO_UITEST_HOST_PASSWORD=… xcodebuild …`; without them the host
/// tests are skipped.
private let HOST_EMAIL = ProcessInfo.processInfo.environment["SEERO_UITEST_HOST_EMAIL"] ?? ""
private let HOST_PASSWORD = ProcessInfo.processInfo.environment["SEERO_UITEST_HOST_PASSWORD"] ?? ""
/// The departure whose manifest is scrolled: its row's whole day label as the app shows it (e.g. "Fri 20 Nov"), from
/// `TEST_RUNNER_SEERO_UITEST_MANIFEST_DAY`; without it, the first row.
private let HOST_MANIFEST_DAY = ProcessInfo.processInfo.environment["SEERO_UITEST_MANIFEST_DAY"] ?? ""
private let WAIT_SECONDS: TimeInterval = 10
/// Rows My trips must show before it is worth scrolling.
private let MY_TRIPS_MIN_ROWS = 3
private let ATTACH_WAIT_SECONDS: TimeInterval = 120
/// After the app is up in attach mode: its first page, and Instruments attaching.
private let ATTACH_SETTLE_SECONDS: UInt32 = 8

private let ITERATIONS = 5
private let FLINGS = 3
private let PRESS_SECONDS: TimeInterval = 0.02
private let FLING_POINTS_PER_SECOND = XCUIGestureVelocity(2500)
private let SETTLE_SECONDS: TimeInterval = 1.5
private let LAUNCH_SETTLE_SECONDS: UInt32 = 4
