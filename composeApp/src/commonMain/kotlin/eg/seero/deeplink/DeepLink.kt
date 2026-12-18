package eg.seero.deeplink

import eg.seero.core.common.locale.AppLanguage

/** Where a link from outside the app (App Link, Universal Link, the `seero://` scheme) asks to go. */
internal sealed interface DeepLink {
    /**
     * The link's `?lang=`, the language it was shared in (M4-M8 for a trip, MDL-M2 for a host or a search): the app
     * switches to it (and stays in it, like a pick in Settings) before opening the page, so it reads as the page that
     * was shared. No `lang`, or anything but `ar`/`en`, leaves the language alone. See [DeepLinkInbox.dispatch].
     */
    val language: AppLanguage? get() = null

    /** A trip's share link, `https://<host>/t/{slug}`. */
    data class Trip(
        val slug: String,
        override val language: AppLanguage? = null,
        /**
         * The link's `?date=` (`YYYY-MM-DD`, M3-M5): the date a "a place opened" email or push points to. Anything
         * that is not a calendar date's shape is no date.
         */
        val date: String? = null,
        /** The link's `?code=` (MPC-M1): a promo code, carried to the hold. See [DeepLinkParser]. */
        val promoCode: String? = null,
    ) : DeepLink

    /**
     * A campaign's share link (MC-M1), `https://<host>/c/{slug}`: the trips staff picked. It carries no language: the
     * page reads in the app's.
     */
    data class Collection(
        val slug: String,
        /** The link's `?code=` (MPC-M1), carried to every trip opened from the campaign's page. */
        val promoCode: String? = null,
    ) : DeepLink

    /** A host's share link (MDL-M2, the `shareUrl` of `getHost`), `https://<host>/h/{slug}`: the host's page. */
    data class Host(
        val slug: String,
        override val language: AppLanguage? = null,
    ) : DeepLink

    /**
     * A search link (MDL-M2), `https://<host>/s?q=&category=`: [query] is the decoded `q` (null when none), [category] a
     * category key (null when none or not a key's shape). Both null is still a search link: it opens search.
     */
    data class Search(
        val query: String? = null,
        val category: String? = null,
        override val language: AppLanguage? = null,
    ) : DeepLink

    /**
     * A booking's page (MDL-M2), `https://<host>/b/{ref}`: its ticket when this phone keeps that booking, otherwise
     * [webUrl] in the browser, where the page asks for the phone number. [ref] is upper case, as the server looks it up.
     */
    data class Booking(
        val ref: String,
        val webUrl: String,
    ) : DeepLink

    /** Anything else, including a malformed link of a known kind: the app opens on the trip list. */
    data object Unknown : DeepLink
}

/**
 * Turns a URL the platform hands over into a [DeepLink].
 *
 * Deliberately strict, and a hand-written grammar rather than a general URL parser, so that what is accepted is
 * exactly what is written here:
 * - the web form: the configured [host] (any port), `https` (plus `http` when [allowsHttp], the local flavor only), and
 *   the path `/t/{slug}`, `/c/{slug}` (MC-M1), `/h/{slug}` or `/b/{ref}` (MDL-M2) with at most one trailing slash, or
 *   `/s` (MDL-M2);
 * - the app's own scheme (MDL-M2), the same paths with the page's letter as the authority: `seero://t/{slug}`,
 *   `seero://c/{slug}`, `seero://h/{slug}`, `seero://b/{ref}`, `seero://s?q=`. Any other `seero:` form is unknown.
 *
 * Query parameters other than `lang`, `date` (M3-M5), `code` (MPC-M1), `q` and `category` (MDL-M2) and the fragment
 * are ignored. `q` is form-decoded (`+` is a space, as the server's search links write it, MDL-B1); the other values are
 * matched raw against their shapes.
 */
internal class DeepLinkParser(
    host: String,
    private val allowsHttp: Boolean,
    /** The web pages' port when not the scheme's default (the local api's 8084): see [bookingOf]. */
    private val webPort: Int? = null,
) {
    private val host = host.lowercase()

    fun parse(url: String): DeepLink {
        val match = UrlShape.matchEntire(url.trim()) ?: return DeepLink.Unknown
        val (rawScheme, authority, rawPath, query) = match.destructured
        val scheme = rawScheme.lowercase()
        val path =
            if (scheme == APP_SCHEME) {
                // The authority names the page, so `seero://t/x` reads as the web's `/t/x`.
                "/$authority$rawPath".takeIf { authority in AppSchemePages }
            } else {
                rawPath.takeIf { isAllowedScheme(scheme) && isOurHost(authority) }
            }
        return path?.let { pageOf(it, query) } ?: DeepLink.Unknown
    }

    /**
     * The Play Store's install referrer (MDL-M2): `slug=<trip>` from a trip page, `collection=<slug>` from a campaign's,
     * `host=<slug>` from a host's (seero-be `SiteLinks`), as the Play client hands it over (`installReferrer`, decoded
     * once). Anything else, a search page's store link included (it sends none), is [DeepLink.Unknown]. Nothing calls
     * this yet: the Play Install Referrer client and the first launch that would read it are M7-M1's.
     */
    fun parseInstallReferrer(referrer: String): DeepLink {
        val query = referrer.trim()
        val trip = param(query, REFERRER_TRIP)
        val collection = param(query, REFERRER_COLLECTION)
        val hostSlug = param(query, REFERRER_HOST)
        return when {
            trip != null -> pageOf("/t/$trip", query = "")
            collection != null -> pageOf("/c/$collection", query = "")
            hostSlug != null -> pageOf("/h/$hostSlug", query = "")
            else -> DeepLink.Unknown
        }
    }

    /** [path] is the URL's raw path (or the scheme form's, rebuilt); [query] its raw query. */
    private fun pageOf(
        path: String,
        query: String,
    ): DeepLink {
        if (SearchPath.matches(path)) return searchOf(query)
        val page = PagePath.matchEntire(path) ?: return DeepLink.Unknown
        val (kind, id) = page.destructured
        return when (kind) {
            // `/c/` and `/t/` never both match: a collection link is never read as a trip's.
            "c" -> if (isSlug(id, COLLECTION_SLUG_MAX_LENGTH)) DeepLink.Collection(id, promoCodeOf(query)) else DeepLink.Unknown
            "t" ->
                if (isSlug(id, SLUG_MAX_LENGTH)) {
                    DeepLink.Trip(slug = id, language = languageOf(query), date = dateOf(query), promoCode = promoCodeOf(query))
                } else {
                    DeepLink.Unknown
                }
            "h" -> if (isSlug(id, HOST_SLUG_MAX_LENGTH)) DeepLink.Host(id, languageOf(query)) else DeepLink.Unknown
            "b" -> if (BookingRef.matches(id)) bookingOf(id.uppercase()) else DeepLink.Unknown
            else -> DeepLink.Unknown
        }
    }

    /** `q` decoded and cleaned as the server's page cleans it; a `category` that is not a key's shape is none. */
    private fun searchOf(query: String): DeepLink.Search {
        val text =
            param(query, QUERY_PARAM)
                ?.let(::formDecoded)
                // Control characters become spaces (seero-be `SearchPageController.clean`), then the contract's length.
                ?.map { if (it.isISOControl()) ' ' else it }
                ?.joinToString("")
                ?.trim()
                ?.take(MAX_QUERY_LENGTH)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
        val category = param(query, CATEGORY_PARAM)?.takeIf { it.length <= CATEGORY_MAX_LENGTH && CategoryKey.matches(it) }
        return DeepLink.Search(query = text, category = category, language = languageOf(query))
    }

    /**
     * The booking's web page, always built from the configured host (never the link as it came: a scheme form has no
     * web page, and the browser gets nothing else a link carried). The local flavor's page is plain http, on the local
     * api's port ([webPort]), whatever port the link named.
     */
    private fun bookingOf(ref: String): DeepLink.Booking {
        val scheme = if (allowsHttp) "http" else "https"
        val port = webPort?.let { ":$it" }.orEmpty()
        return DeepLink.Booking(ref, webUrl = "$scheme://$host$port/b/$ref")
    }

    private fun isSlug(
        candidate: String,
        maxLength: Int,
    ): Boolean = candidate.length <= maxLength && Slug.matches(candidate)

    private fun isAllowedScheme(scheme: String): Boolean = scheme == "https" || (allowsHttp && scheme == "http")

    /** User-info is refused outright: `https://seero.eg@evil.example/` is a link to evil.example. */
    private fun isOurHost(authority: String): Boolean {
        if ('@' in authority) return false
        val hostAndPort = HostAndPort.matchEntire(authority) ?: return false
        return hostAndPort.groupValues[1].lowercase() == host
    }

    /** Exactly `ar` or `en`, as the backend's `PageLanguage` reads it; anything else is no language. */
    private fun languageOf(query: String): AppLanguage? {
        val value = param(query, LANG_PARAM)?.lowercase() ?: return null
        return AppLanguage.entries.firstOrNull { it.tag == value }
    }

    /** `YYYY-MM-DD` as the server writes it (`?date=`, openapi `joinWaitlist`); the trip page checks it is a real day. */
    private fun dateOf(query: String): String? = param(query, DATE_PARAM)?.takeIf { DateShape.matches(it) }

    /**
     * A promo code's shape (MPC rule: 4–20 letters or digits, case-insensitive), upper case; anything else (percent
     * encoding included) is no code, and the link still opens. The server decides whether it applies.
     */
    private fun promoCodeOf(query: String): String? = param(query, CODE_PARAM)?.takeIf { PromoCodeShape.matches(it) }?.uppercase()

    private fun param(
        query: String,
        name: String,
    ): String? =
        query
            .split('&')
            .firstOrNull { it.substringBefore('=') == name }
            ?.substringAfter('=', missingDelimiterValue = "")
            ?.trim()

    private companion object {
        /** The app's own scheme (MDL-M2), the same in every flavor (the manifest's and Info.plist's URL scheme). */
        const val APP_SCHEME = "seero"

        /** The page letters the scheme form takes as its authority. */
        val AppSchemePages = setOf("t", "c", "h", "b", "s")

        val DateShape = Regex("""^\d{4}-\d{2}-\d{2}$""")

        const val DATE_PARAM = "date"

        const val CODE_PARAM = "code"

        const val QUERY_PARAM = "q"

        const val CATEGORY_PARAM = "category"

        /** seero-be `SiteLinks`' store links: `referrer=slug%3D…`, `collection%3D…` and `host%3D…`. */
        const val REFERRER_TRIP = "slug"
        const val REFERRER_COLLECTION = "collection"
        const val REFERRER_HOST = "host"

        /** `PromoPreviewRequest.code` as the MPC rule has it: 4–20 ASCII letters or digits. */
        val PromoCodeShape = Regex("""^[A-Za-z0-9]{4,20}$""")

        /** scheme :// authority, then an optional path, query and fragment (RFC 3986, appendix B). */
        val UrlShape = Regex("""^([A-Za-z][A-Za-z0-9+.-]*)://([^/?#]*)([^?#]*)(?:\?([^#]*))?(?:#.*)?$""")

        val HostAndPort = Regex("""^([^:]+)(?::\d{1,5})?$""")

        /**
         * `/{t|c|h|b}/{id}` or the same with one trailing slash. Nothing deeper, and `/T/` is not `/t/` (nor is it on the
         * web).
         */
        val PagePath = Regex("""^/([tchb])/([^/]+)/?$""")

        /** The search page, `/s` or `/s/` (the AASA's `/s` component, seero-be `WellKnownController.APP_PATHS`). */
        val SearchPath = Regex("""^/s/?$""")

        /**
         * The backend's slug rule, `chk_trip_slug` in seero-be `V3__trip.sql` (`chk_host_slug`, V17, is the same).
         * Matched against the raw path, so a percent-encoded character is simply not a slug.
         */
        val Slug = Regex("""^[a-z0-9]+(-[a-z0-9]+)*$""")

        /** `trip.slug varchar(160)`. */
        const val SLUG_MAX_LENGTH = 160

        /** `trip_collection.slug varchar(80)`, the trip slug's shape (`chk_trip_collection_slug`, seero-be V600). */
        const val COLLECTION_SLUG_MAX_LENGTH = 80

        /** `host.slug varchar(80)` (seero-be V17). */
        const val HOST_SLUG_MAX_LENGTH = 80

        /**
         * A booking reference (`BRL-7K4M2X9P`, seero-be `BookingRef`: a brand prefix, a dash, eight characters) loosely,
         * as a push tap's is taken ([DeepLinkInbox]): letters, digits and dashes. The phone's store or the web page
         * decides whether it is one.
         */
        val BookingRef = Regex("""^[A-Za-z0-9-]{1,64}$""")

        /** `chk_category_key` (seero-be V3): a lower-case letter, then lower-case letters, digits and underscores. */
        val CategoryKey = Regex("""^[a-z][a-z0-9_]*$""")

        /** No category key is near this long; a longer value is not one. */
        const val CATEGORY_MAX_LENGTH = 64

        /** `listTrips` `q` maxLength, which the server's search page cuts to as well. */
        const val MAX_QUERY_LENGTH = 80

        const val LANG_PARAM = "lang"
    }
}

/**
 * [value] as an HTML form encodes it (`application/x-www-form-urlencoded`, which the server's search links use, MDL-B1):
 * `+` is a space, `%XX` a byte, runs of bytes UTF-8; any other character is itself. Done here, the same on both
 * platforms, because iOS's `URLComponents` would leave `+` alone. Null when an escape is malformed or its bytes are not
 * UTF-8: such a link has no query.
 */
internal fun formDecoded(value: String): String? {
    val out = StringBuilder(value.length)
    val bytes = ArrayList<Byte>()
    var i = 0
    while (i < value.length) {
        val c = value[i]
        if (c == '%') {
            val high = value.getOrNull(i + 1)?.hexValue() ?: return null
            val low = value.getOrNull(i + 2)?.hexValue() ?: return null
            bytes += (high * HEX_RADIX + low).toByte()
            i += ESCAPE_LENGTH
            continue
        }
        if (!out.appendUtf8(bytes)) return null
        out.append(if (c == '+') ' ' else c)
        i++
    }
    return if (out.appendUtf8(bytes)) out.toString() else null
}

/** An ASCII hex digit's value; null for anything else (`digitToIntOrNull` would take other scripts' digits too). */
private fun Char.hexValue(): Int? =
    when (this) {
        in '0'..'9' -> this - '0'
        in 'a'..'f' -> this - 'a' + DECIMAL_DIGITS
        in 'A'..'F' -> this - 'A' + DECIMAL_DIGITS
        else -> null
    }

/**
 * Appends [bytes] decoded as UTF-8 and empties it; false when they are not UTF-8. Checked by a round trip rather than a
 * throwing decode: what is not UTF-8 decodes with replacement characters, which do not encode back to the same bytes.
 */
private fun StringBuilder.appendUtf8(bytes: MutableList<Byte>): Boolean {
    if (bytes.isEmpty()) return true
    val raw = bytes.toByteArray()
    val text = raw.decodeToString()
    if (!text.encodeToByteArray().contentEquals(raw)) return false
    bytes.clear()
    append(text)
    return true
}

private const val HEX_RADIX = 16

private const val DECIMAL_DIGITS = 10

/** `%` and two hex digits. */
private const val ESCAPE_LENGTH = 3
