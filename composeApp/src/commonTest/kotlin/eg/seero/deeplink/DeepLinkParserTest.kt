package eg.seero.deeplink

import eg.seero.core.common.locale.AppLanguage
import kotlin.test.Test
import kotlin.test.assertEquals

class DeepLinkParserTest {
    private val prod = DeepLinkParser(host = "seero.eg", allowsHttp = false)
    private val local = DeepLinkParser(host = "localhost", allowsHttp = true)

    private fun assertTrip(
        slug: String,
        url: String,
        parser: DeepLinkParser = prod,
        language: AppLanguage? = null,
    ) = assertEquals(DeepLink.Trip(slug, language), parser.parse(url), url)

    private fun assertUnknown(
        url: String,
        parser: DeepLinkParser = prod,
    ) = assertEquals(DeepLink.Unknown, parser.parse(url), url)

    @Test
    fun `a waiting-list link opens its trip on the date it names - M3-M5`() {
        assertEquals(
            DeepLink.Trip("burullus-dawn", date = "2026-10-24"),
            prod.parse("https://seero.eg/t/burullus-dawn?date=2026-10-24"),
        )
        assertEquals(
            DeepLink.Trip("burullus-dawn", AppLanguage.ENGLISH, date = "2026-10-24"),
            prod.parse("https://seero.eg/t/burullus-dawn?lang=en&date=2026-10-24"),
        )
        listOf("24-10-2026", "2026-10-24T05:00", "", "tomorrow").forEach { date ->
            assertEquals(DeepLink.Trip("burullus-dawn"), prod.parse("https://seero.eg/t/burullus-dawn?date=$date"), "date=$date is no date")
        }
    }

    @Test
    fun `a promo code in a trip or campaign link is read upper case - MPC-M1`() {
        assertEquals(
            DeepLink.Trip("burullus-dawn", AppLanguage.ENGLISH, promoCode = "SUMMER25"),
            prod.parse("https://seero.eg/t/burullus-dawn?lang=en&code=summer25"),
        )
        assertEquals(DeepLink.Collection("all-in-trips", promoCode = "EID10"), prod.parse("https://seero.eg/c/all-in-trips?code=EID10"))
        // Not a code's shape: the link still opens, without a code.
        listOf("abc", "A".repeat(21), "SUMMER%2025", "SUM-MER", "", "سمر2025").forEach { code ->
            assertEquals(DeepLink.Trip("burullus-dawn"), prod.parse("https://seero.eg/t/burullus-dawn?code=$code"), "code=$code is no code")
        }
    }

    @Test
    fun `a share link opens its trip`() {
        assertTrip("burullus-dawn", "https://seero.eg/t/burullus-dawn")
        assertTrip("a", "https://seero.eg/t/a")
        assertTrip("trip-2-day-3", "https://seero.eg/t/trip-2-day-3")
        assertTrip("123", "https://seero.eg/t/123")
    }

    @Test
    fun `a trailing slash is the same trip`() {
        assertTrip("burullus-dawn", "https://seero.eg/t/burullus-dawn/")
        assertUnknown("https://seero.eg/t/burullus-dawn//")
    }

    @Test
    fun `slugs the backend would refuse are not trips`() {
        // chk_trip_slug: ^[a-z0-9]+(-[a-z0-9]+)*$
        listOf(
            "Burullus-Dawn",
            "burullus_dawn",
            "-burullus",
            "burullus-",
            "burullus--dawn",
            "burullus.dawn",
            "burullus%20dawn",
            "%62urullus",
            "سيرو",
            "x;end",
            "x\"y",
        ).forEach { assertUnknown("https://seero.eg/t/$it") }
    }

    @Test
    fun `a slug is at most 160 characters like the column`() {
        val longest = "a".repeat(160)
        assertTrip(longest, "https://seero.eg/t/$longest")
        assertUnknown("https://seero.eg/t/${"a".repeat(161)}")
    }

    @Test
    fun `a campaign link opens its page - MC-M1`() {
        assertEquals(DeepLink.Collection("all-in-trips"), prod.parse("https://seero.eg/c/all-in-trips"))
        assertEquals(DeepLink.Collection("all-in-trips"), prod.parse("https://seero.eg/c/all-in-trips/?utm_source=wa#top"))
        // It carries no language: a `lang` on it is ignored.
        assertEquals(DeepLink.Collection("all-in-trips"), prod.parse("https://seero.eg/c/all-in-trips?lang=en"))
        assertEquals(DeepLink.Collection("all-in-trips"), local.parse("http://localhost:8084/c/all-in-trips"))
        assertUnknown("http://seero.eg/c/all-in-trips")
        assertUnknown("https://evil.example/c/all-in-trips")
    }

    @Test
    fun `a campaign slug is the trip slug's shape - at most 80 characters like its column`() {
        listOf("All-In", "all_in", "-all", "all--in", "all%20in", "", "a/b").forEach { assertUnknown("https://seero.eg/c/$it") }
        assertUnknown("https://seero.eg/c/all-in-trips//")
        assertUnknown("https://seero.eg/C/all-in-trips")
        val longest = "a".repeat(80)
        assertEquals(DeepLink.Collection(longest), prod.parse("https://seero.eg/c/$longest"))
        assertUnknown("https://seero.eg/c/${"a".repeat(81)}")
    }

    @Test
    fun `other paths open the list`() {
        listOf(
            "https://seero.eg",
            "https://seero.eg/",
            "https://seero.eg/t",
            "https://seero.eg/t/",
            "https://seero.eg/t/a/b",
            "https://seero.eg/T/burullus-dawn",
            "https://seero.eg/b/BHR-7K2Q",
            "https://seero.eg/trips/burullus-dawn",
            "https://seero.eg/x/t/burullus-dawn",
            "https://seero.eg/.well-known/assetlinks.json",
        ).forEach { assertUnknown(it) }
    }

    @Test
    fun `lang is read while every other query parameter and the fragment are ignored`() {
        assertTrip("burullus-dawn", "https://seero.eg/t/burullus-dawn?lang=en", language = AppLanguage.ENGLISH)
        assertTrip("burullus-dawn", "https://seero.eg/t/burullus-dawn?lang=ar", language = AppLanguage.ARABIC)
        assertTrip(
            "burullus-dawn",
            "https://seero.eg/t/burullus-dawn/?utm_source=fb&lang=EN&fbclid=x#dates",
            language = AppLanguage.ENGLISH,
        )
        assertTrip("burullus-dawn", "https://seero.eg/t/burullus-dawn?utm_source=fb&fbclid=IwAR0")
        assertTrip("burullus-dawn", "https://seero.eg/t/burullus-dawn#top")
        assertTrip("burullus-dawn", "https://seero.eg/t/burullus-dawn?")
    }

    @Test
    fun `a lang the backend does not carry is no language rather than Arabic`() {
        listOf("fr", "english", "", "e", "ar-EG").forEach {
            assertTrip("burullus-dawn", "https://seero.eg/t/burullus-dawn?lang=$it")
        }
        assertTrip("burullus-dawn", "https://seero.eg/t/burullus-dawn?lang")
        assertTrip("burullus-dawn", "https://seero.eg/t/burullus-dawn?language=en")
    }

    @Test
    fun `https only unless the flavor allows http`() {
        assertUnknown("http://seero.eg/t/burullus-dawn")
        assertUnknown("ftp://seero.eg/t/burullus-dawn")
        assertUnknown("intent://seero.eg/t/burullus-dawn#Intent;scheme=https;end")
        assertTrip("burullus-dawn", "HTTPS://seero.eg/t/burullus-dawn")

        assertTrip("burullus-dawn", "http://localhost:8084/t/burullus-dawn", local)
        assertTrip("burullus-dawn", "https://localhost/t/burullus-dawn", local)
    }

    @Test
    fun `another host is not ours`() {
        listOf(
            "https://evil.example/t/burullus-dawn",
            "https://seero.eg.evil.example/t/burullus-dawn",
            "https://www.seero.eg/t/burullus-dawn",
            "https://seero.egx/t/burullus-dawn",
            "https://xseero.eg/t/burullus-dawn",
            "https:///t/burullus-dawn",
            "https://seero.eg:/t/burullus-dawn",
            "https://seero.eg:abc/t/burullus-dawn",
        ).forEach { assertUnknown(it) }
    }

    @Test
    fun `user-info in front of our host is a link to another host`() {
        assertUnknown("https://seero.eg@evil.example/t/burullus-dawn")
        assertUnknown("https://x@seero.eg/t/burullus-dawn")
        assertUnknown("https://x;end@seero.eg/t/burullus-dawn")
    }

    @Test
    fun `the host matches without case and with any port`() {
        assertTrip("burullus-dawn", "https://SEERO.EG/t/burullus-dawn")
        assertTrip("burullus-dawn", "https://seero.eg:443/t/burullus-dawn")
        assertEquals(
            DeepLink.Trip("burullus-dawn"),
            DeepLinkParser(host = "Seero.EG", allowsHttp = false).parse("https://seero.eg/t/burullus-dawn"),
        )
    }

    @Test
    fun `text that is not an absolute url opens the list`() {
        listOf(
            "",
            "   ",
            "/t/burullus-dawn",
            "seero.eg/t/burullus-dawn",
            "//seero.eg/t/burullus-dawn",
            "https:/seero.eg/t/burullus-dawn",
            "burullus-dawn",
        ).forEach { assertUnknown(it) }
    }

    @Test
    fun `surrounding whitespace is not part of the link`() {
        assertTrip("burullus-dawn", "  https://seero.eg/t/burullus-dawn\n")
    }
}
