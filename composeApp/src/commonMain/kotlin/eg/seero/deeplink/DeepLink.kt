package eg.seero.deeplink

import eg.seero.core.common.locale.AppLanguage

/** Where a link from outside the app (App Link, Universal Link) asks to go. */
internal sealed interface DeepLink {
    /**
     * A trip's share link, `https://<host>/t/{slug}`.
     *
     * [language] is the link's `?lang=`, the language it was shared in. Since M4-M8 it is applied: the
     * app switches to it (and stays in it, like a pick in Settings) before opening the trip, so the trip
     * reads as the page that was shared. No `lang`, or anything but `ar`/`en`, leaves the language alone.
     */
    data class Trip(
        val slug: String,
        val language: AppLanguage? = null,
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

    /** Anything else, including a malformed trip or campaign link: the app opens on the trip list. */
    data object Unknown : DeepLink
}

/**
 * Turns a URL the platform hands over into a [DeepLink].
 *
 * Deliberately strict, and a hand-written grammar rather than a general URL parser, so that what is
 * accepted is exactly what is written here: the configured [host] (any port), `https` (plus `http`
 * when [allowsHttp], the local flavor only), and the path `/t/{slug}` or, since MC-M1, `/c/{slug}`, with at most one
 * trailing slash.
 * Query parameters other than `lang`, `date` (M3-M5) and `code` (MPC-M1) and the fragment are ignored.
 */
internal class DeepLinkParser(
    host: String,
    private val allowsHttp: Boolean,
) {
    private val host = host.lowercase()

    fun parse(url: String): DeepLink {
        val match = UrlShape.matchEntire(url.trim()) ?: return DeepLink.Unknown
        val (scheme, authority, path, query) = match.destructured
        if (!isAllowedScheme(scheme.lowercase()) || !isOurHost(authority)) return DeepLink.Unknown

        // `/c/` and `/t/` never both match: a collection link is never read as a trip's.
        val collection = CollectionPath.matchEntire(path)?.groupValues?.get(1)
        val trip = TripPath.matchEntire(path)?.groupValues?.get(1)
        return when {
            collection != null ->
                if (isSlug(
                        collection,
                        COLLECTION_SLUG_MAX_LENGTH,
                    )
                ) {
                    DeepLink.Collection(collection, promoCodeOf(query))
                } else {
                    DeepLink.Unknown
                }
            trip != null && isSlug(trip, SLUG_MAX_LENGTH) ->
                DeepLink.Trip(slug = trip, language = languageOf(query), date = dateOf(query), promoCode = promoCodeOf(query))
            else -> DeepLink.Unknown
        }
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
        val DateShape = Regex("""^\d{4}-\d{2}-\d{2}$""")

        const val DATE_PARAM = "date"

        const val CODE_PARAM = "code"

        /** `PromoPreviewRequest.code` as the MPC rule has it: 4–20 ASCII letters or digits. */
        val PromoCodeShape = Regex("""^[A-Za-z0-9]{4,20}$""")

        /** scheme :// authority, then an optional path, query and fragment (RFC 3986, appendix B). */
        val UrlShape = Regex("""^([A-Za-z][A-Za-z0-9+.-]*)://([^/?#]*)([^?#]*)(?:\?([^#]*))?(?:#.*)?$""")

        val HostAndPort = Regex("""^([^:]+)(?::\d{1,5})?$""")

        /** `/t/{slug}` or `/t/{slug}/`. Nothing else under `/t/`, and `/T/` is not `/t/` (nor is it on the web). */
        val TripPath = Regex("""^/t/([^/]+)/?$""")

        /**
         * The backend's slug rule, `chk_trip_slug` in seero-be `V3__trip.sql`. Matched against the raw path,
         * so a percent-encoded character is simply not a slug.
         */
        val Slug = Regex("""^[a-z0-9]+(-[a-z0-9]+)*$""")

        /** `trip.slug varchar(160)`. */
        const val SLUG_MAX_LENGTH = 160

        /** `/c/{slug}` or `/c/{slug}/` (MC-M1), as [TripPath]. */
        val CollectionPath = Regex("""^/c/([^/]+)/?$""")

        /** `trip_collection.slug varchar(80)`, the trip slug's shape (`chk_trip_collection_slug`, seero-be V600). */
        const val COLLECTION_SLUG_MAX_LENGTH = 80

        const val LANG_PARAM = "lang"
    }
}
