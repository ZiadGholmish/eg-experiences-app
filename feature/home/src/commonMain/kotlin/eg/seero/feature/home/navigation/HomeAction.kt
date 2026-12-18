package eg.seero.feature.home.navigation

/**
 * What a tap on Home asks the app to do: a banner (openapi `HomeAction`), a category chip, a trip
 * row's "See all" (`HomeSeeAll`, M4-M1b), a host, departure or review card (MH-M1), or a hosts row's "See all" (MV-M1). Public because
 * the app's NavHost decides where each goes; a `none` banner (or one whose value is unusable) is simply not tappable and never produces one of these.
 * Neither, for now, is a `url` banner: the app has no in-app browser to open it in yet.
 */
sealed interface HomeAction {
    /**
     * `trip`: open the trip page of [slug]. [date] (`YYYY-MM-DD`, MH-M1) opens it on that date: a "leaving
     * soon" card's. The page picks it only if its fresh dates still list it (seats are hints).
     */
    data class OpenTrip(
        val slug: String,
        val date: String? = null,
    ) : HomeAction

    /**
     * A host card (MH-M1, `hosts` sections): the host's public page of [slug]. [name] and [avatar] (a URL) are
     * what the card showed, for the page's header to draw before `getHost` answers.
     */
    data class OpenHost(
        val slug: String,
        val name: String? = null,
        val avatar: String? = null,
    ) : HomeAction

    /**
     * A `hosts` section's "See all" (MV-M1): the hosts directory, top rated first. Client-side: the contract gives
     * hosts sections no `seeAll` (MH-B2), and the directory is the whole list behind any of them.
     */
    data object OpenHosts : HomeAction

    /**
     * A review card's author name (MP-M2): the profile page of the traveller [publicId] (`HomeReview.authorPublicId`,
     * sent only while that profile is public). Since GAP-M2 only a name with that id is a link (a private author's is
     * plain text), so [publicId] is set; it stays nullable as the profile route's is. The rest of the card still opens its trip.
     */
    data class OpenTraveller(
        val publicId: String?,
    ) : HomeAction

    /**
     * `category`: the category page for [key] (the `category` filter of `GET /trips`). [title] is the
     * label the opener already shows (a chip's, a row's), drawn until the page's own facets arrive;
     * null from a banner, which only knows the key.
     *
     * [sharedKey] names the element tapped (a chip, a row's title) so it can morph into the page's
     * header during the screen transition (M4-M6); null when nothing morphs (a banner).
     */
    data class OpenCategory(
        val key: String,
        val title: String? = null,
        val sharedKey: String? = null,
    ) : HomeAction

    /**
     * A trip row's "See all" for a row that is not one category: every trip of section [sectionId]
     * (`GET /home/sections/{id}/trips`). [title] is the row's, which that endpoint does not return.
     * [sharedKey]: the row title that morphs into the page's heading (M4-M6).
     */
    data class OpenSection(
        val sectionId: String,
        val title: String? = null,
        val sharedKey: String? = null,
    ) : HomeAction

    /**
     * `collection` (MC-M1): a campaign's page, the trips staff picked for [slug] (`getCollection`). From a banner
     * (`HomeAction.type`, no [title]) or a row's "See all" drawn from a collection (`HomeSeeAll.type`; [title] is the
     * row's, [sharedKey] the row title that morphs into the page's heading).
     */
    data class OpenCollection(
        val slug: String,
        val title: String? = null,
        val sharedKey: String? = null,
    ) : HomeAction
}
