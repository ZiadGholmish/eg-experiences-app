package eg.seero.feature.hostworkspace.data

/**
 * A WhatsApp group invite link, checked as the server checks it (seero-be `GroupInviteLink`, MW2-B1) so the host hears
 * about a wrong paste before anything is sent: `https://chat.whatsapp.com/<code>` with a code of 16 to 64 letters and
 * digits; `http`, an upper-case host, `/invite/`, a trailing `/` and a query (`?mode=…`, which WhatsApp's share sheet
 * adds) are taken. Only that host: a look-alike, user-info, a port or another path would send travellers elsewhere.
 * The server stays the judge; this only spares a round trip.
 */
internal object GroupInviteLink {
    /** openapi `setGroupLink.url.maxLength`. */
    const val MAX_INPUT = 200

    private const val BASE = "https://chat.whatsapp.com/"

    // One case-insensitive pattern rather than the server's inline `(?i:…)` groups: the code's class already spans both
    // cases, so the meaning is the same on every Kotlin regex engine (iOS's included).
    private val PATTERN =
        Regex(
            "^https?://chat\\.whatsapp\\.com/(?:invite/)?([a-z0-9]{$MIN_CODE,$MAX_CODE})/?(?:\\?[^#\\s]*)?$",
            RegexOption.IGNORE_CASE,
        )

    /** [raw] as the canonical link the server would store, or null when it is not a group invite link. */
    fun canonical(raw: String): String? {
        val text = raw.trim()
        if (text.length > MAX_INPUT) return null
        val code = PATTERN.matchEntire(text)?.groupValues?.get(1) ?: return null
        return BASE + code
    }

    /** Invite codes are 22 characters today; the server's loose range. */
    private const val MIN_CODE = 16
    private const val MAX_CODE = 64
}
