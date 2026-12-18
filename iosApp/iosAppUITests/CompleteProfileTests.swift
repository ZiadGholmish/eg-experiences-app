import XCTest

/// The first-sign-in sheet's fields on iOS (bug fix, 2026-12-09): a name and a mobile number typed one key at a time, as
/// a person does, stay in the order typed. The bug threw the cursor to the field's start after the first key into an
/// empty field, so "01012345678" came out "10123456780" and "Mona Ali" "ona AliM" (SeeroFormField's `FieldText`).
///
/// Needs the Local app (fake sign-in) against a local api, like the scroll tests, and an account the api has no name or phone
/// for, so the sheet shows after signing in; it never saves, so the account stays that way. In the `iosAppScrollTests`
/// scheme (which runs every test of this target): `xcodebuild test -scheme iosAppScrollTests
/// -only-testing:iosAppUITests/CompleteProfileTests …`.
final class CompleteProfileTests: XCTestCase {
    override func setUp() {
        // Both fields are checked, so one failing still reports the other.
        continueAfterFailure = true
    }

    func testNameAndPhoneKeepTheOrderTyped() throws {
        let app = XCUIApplication()
        app.launch()
        sleep(LAUNCH_SETTLE_SECONDS)
        let phone = try openSheet(app)
        let name = app.descendants(matching: .any)["profile_name"].firstMatch
        name.tap()
        Thread.sleep(forTimeInterval: KEY_SECONDS)
        for key in NAME {
            name.typeText(String(key))
            Thread.sleep(forTimeInterval: KEY_SECONDS)
        }
        let typedName = name.value as? String
        phone.tap()
        Thread.sleep(forTimeInterval: KEY_SECONDS)
        // One key at a time, as a person types (typeText goes through the same text input as a key on the pad; the
        // simulator's pad may be hidden behind a hardware keyboard): a screenshot after each shows where the cursor is.
        for (index, key) in MOBILE.enumerated() {
            phone.typeText(String(key))
            Thread.sleep(forTimeInterval: KEY_SECONDS)
            attach(app, "key \(index + 1)", tree: false)
        }
        // A backspace and the key again (review round 1: an edit back to the text last drawn was lost).
        phone.typeText(XCUIKeyboardKey.delete.rawValue)
        Thread.sleep(forTimeInterval: KEY_SECONDS)
        phone.typeText(String(MOBILE.last!))
        Thread.sleep(forTimeInterval: KEY_SECONDS)
        attach(app, "typed")
        XCTAssertEqual(phone.value as? String, MOBILE)
        XCTAssertEqual(typedName, NAME)
    }

    /// Profile → the first sign-in button (the Local build's fake sign-in); the sheet comes up over the tab.
    private func openSheet(_ app: XCUIApplication) throws -> XCUIElement {
        let any = app.descendants(matching: .any)
        let phone = any["profile_phone"].firstMatch
        if !phone.exists {
            app.tabBars.buttons.element(boundBy: PROFILE_TAB).tap()
            sleep(LAUNCH_SETTLE_SECONDS)
            let signIn = app.buttons.matching(NSPredicate(format: "label CONTAINS 'Google' OR label CONTAINS 'Apple'")).firstMatch
            if !signIn.exists {
                attach(app, "no sign-in button")
                throw XCTSkip("Already signed in without the sheet: sign out (or erase the simulator) first.")
            }
            signIn.tap()
        }
        if !phone.waitForExistence(timeout: WAIT_SECONDS) {
            attach(app, "no sheet")
            throw XCTSkip("No complete-profile sheet after signing in: the account already has a name and phone.")
        }
        return phone
    }

    private func attach(_ app: XCUIApplication, _ name: String, tree withTree: Bool = true) {
        let shot = XCTAttachment(screenshot: app.screenshot())
        shot.name = name
        shot.lifetime = .keepAlways
        add(shot)
        guard withTree else { return }
        let tree = XCTAttachment(string: app.debugDescription)
        tree.name = name + " tree"
        tree.lifetime = .keepAlways
        add(tree)
    }
}

private let NAME = "Mona Ali"
/// An Egyptian mobile as typed (11 digits).
private let MOBILE = "01012345678"
/// Profile in `AppTab`'s order (Home, Map, Hosts, My trips, Profile).
private let PROFILE_TAB = 4
private let KEY_SECONDS: TimeInterval = 0.25
private let WAIT_SECONDS: TimeInterval = 10
private let LAUNCH_SETTLE_SECONDS: UInt32 = 4
