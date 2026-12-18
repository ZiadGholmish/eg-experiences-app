package eg.seero.feature.auth.navigation

/**
 * Opens "One more step" over the current screen for a signed-in account whose name or phone is missing (GAP-M4, user
 * 2026-12-18: "if the user didn't enter the details we just show the sheet before clicking pay"). Checkout's pay button
 * uses it, through `:composeApp`, so feature:booking does not depend on this feature.
 *
 * Only what the account lacks is asked (read from `getMe`), prefilled with [ask]'s contact where the account has nothing,
 * as after a sign-in (GAP-M1). Nothing is asked when the app is signed out or the account turns out complete; in that
 * last case the session is brought up to date instead. Returns at once: the read runs on the app's lifetime, not the
 * caller's.
 */
fun interface MissingProfileAsk {
    fun ask(
        contactName: String?,
        contactPhone: String?,
    )
}
