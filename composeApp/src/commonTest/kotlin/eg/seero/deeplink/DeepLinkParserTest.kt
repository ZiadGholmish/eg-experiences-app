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
            "https://seero.eg/b/",
            "https://seero.eg/b/BRL-7K4M2X9P/x",
            "https://seero.eg/h/",
            "https://seero.eg/H/burullus-travels",
            "https://seero.eg/search?q=x",
            "https://seero.eg/sx",
            "https://seero.eg/s/x",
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
    fun `a host link opens the host's page - with its lang - MDL-M2`() {
        assertEquals(DeepLink.Host("burullus-travels"), prod.parse("https://seero.eg/h/burullus-travels"))
        assertEquals(DeepLink.Host("burullus-travels"), prod.parse("https://seero.eg/h/burullus-travels/?utm_source=wa#trips"))
        assertEquals(DeepLink.Host("burullus-travels", AppLanguage.ENGLISH), prod.parse("https://seero.eg/h/burullus-travels?lang=en"))
        assertEquals(DeepLink.Host("lake-days"), local.parse("http://localhost:8084/h/lake-days"))
        // chk_host_slug, host.slug varchar(80).
        listOf("Burullus", "burullus_travels", "-x", "x--y", "x%20y", "سيرو", "a".repeat(81)).forEach {
            assertUnknown("https://seero.eg/h/$it")
        }
        assertEquals(DeepLink.Host("a".repeat(80)), prod.parse("https://seero.eg/h/${"a".repeat(80)}"))
        assertUnknown("http://seero.eg/h/burullus-travels")
        assertUnknown("https://evil.example/h/burullus-travels")
    }

    @Test
    fun `a search link carries its text - category and lang - MDL-M2`() {
        assertEquals(DeepLink.Search("felucca"), prod.parse("https://seero.eg/s?q=felucca"))
        assertEquals(
            DeepLink.Search("felucca", "on_the_boat", AppLanguage.ENGLISH),
            prod.parse("https://seero.eg/s?q=felucca&category=on_the_boat&lang=en"),
        )
        assertEquals(DeepLink.Search(category = "on_the_boat"), prod.parse("https://seero.eg/s?category=on_the_boat"))
        assertEquals(DeepLink.Search(), prod.parse("https://seero.eg/s"))
        assertEquals(DeepLink.Search(), prod.parse("https://seero.eg/s/"))
        assertEquals(DeepLink.Search(), prod.parse("https://seero.eg/s?q=&category="))
        assertEquals(DeepLink.Search("felucca"), local.parse("http://localhost:8084/s?q=felucca"))
    }

    @Test
    fun `a search link's plus is a space and its escapes are UTF-8 - the same on both platforms - MDL-B1`() {
        // seero-be SiteLinks.searchPage form-encodes `q` (URLEncoder): spaces as `+`, Arabic as percent-encoded UTF-8.
        assertEquals(DeepLink.Search("lake birds"), prod.parse("https://seero.eg/s?q=lake+birds"))
        assertEquals(DeepLink.Search("lake birds"), prod.parse("https://seero.eg/s?q=lake%20birds"))
        assertEquals(DeepLink.Search("برلس"), prod.parse("https://seero.eg/s?q=%D8%A8%D8%B1%D9%84%D8%B3"))
        assertEquals(DeepLink.Search("رحلة برلس"), prod.parse("https://seero.eg/s?q=%D8%B1%D8%AD%D9%84%D8%A9+%D8%A8%D8%B1%D9%84%D8%B3"))
        // An encoded plus is a plus; an encoded `&` and `=` stay in the text rather than adding a parameter.
        assertEquals(DeepLink.Search("c++"), prod.parse("https://seero.eg/s?q=c%2B%2B"))
        assertEquals(DeepLink.Search("a&category=x"), prod.parse("https://seero.eg/s?q=a%26category%3Dx"))
        // A malformed escape or bytes that are not UTF-8: no text, the link still opens search.
        listOf("%", "%D8", "%ZZ", "%D8%", "%FF%FE", "%C3%28").forEach {
            assertEquals(DeepLink.Search(), prod.parse("https://seero.eg/s?q=$it"), "q=$it")
        }
        // Control characters become spaces, the text is trimmed and cut to listTrips' 80.
        assertEquals(DeepLink.Search("a b"), prod.parse("https://seero.eg/s?q=+a%00b%0A+"))
        assertEquals(DeepLink.Search("x".repeat(80)), prod.parse("https://seero.eg/s?q=${"x".repeat(81)}"))
        assertEquals(DeepLink.Search(), prod.parse("https://seero.eg/s?q=+++"))
    }

    @Test
    fun `a category that is not a key's shape is no category - MDL-M2`() {
        // chk_category_key: ^[a-z][a-z0-9_]*$
        listOf("On_The_Boat", "1boat", "on-the-boat", "on%20boat", "", "a".repeat(65)).forEach {
            assertEquals(DeepLink.Search("x y"), prod.parse("https://seero.eg/s?q=x+y&category=$it"), "category=$it")
        }
    }

    @Test
    fun `a booking link names its reference upper case and the web page on our host - MDL-M2`() {
        assertEquals(DeepLink.Booking("BRL-7K4M2X9P", "https://seero.eg/b/BRL-7K4M2X9P"), prod.parse("https://seero.eg/b/BRL-7K4M2X9P"))
        assertEquals(
            DeepLink.Booking("BRL-7K4M2X9P", "https://seero.eg/b/BRL-7K4M2X9P"),
            prod.parse("https://SEERO.eg:443/b/brl-7k4m2x9p/?x=1#y"),
        )
        assertEquals(
            DeepLink.Booking("BRL-7K4M2X9P", "http://localhost/b/BRL-7K4M2X9P"),
            local.parse("http://localhost:8084/b/BRL-7K4M2X9P"),
        )
        // The local flavor names its api's port (MDL-M2 review #3): the browser opens the page the local api serves.
        val localApi = DeepLinkParser(host = "localhost", allowsHttp = true, webPort = 8084)
        assertEquals(DeepLink.Booking("BRL-7K4M2X9P", "http://localhost:8084/b/BRL-7K4M2X9P"), localApi.parse("seero://b/BRL-7K4M2X9P"))
        assertEquals(
            DeepLink.Booking("BRL-7K4M2X9P", "http://localhost:8084/b/BRL-7K4M2X9P"),
            localApi.parse("http://localhost/b/BRL-7K4M2X9P"),
        )
        listOf("BRL_7K4M", "BRL%2D7K4M", "a".repeat(65), "BRL 7K4M").forEach { assertUnknown("https://seero.eg/b/$it") }
    }

    @Test
    fun `the seero scheme reads as the web paths - on every flavor - MDL-M2`() {
        listOf(prod, local).forEach { parser ->
            assertEquals(DeepLink.Trip("burullus-dawn", AppLanguage.ENGLISH), parser.parse("seero://t/burullus-dawn?lang=en"))
            assertEquals(DeepLink.Collection("all-in-trips", "EID10"), parser.parse("seero://c/all-in-trips?code=EID10"))
            assertEquals(DeepLink.Host("burullus-travels"), parser.parse("seero://h/burullus-travels/"))
            assertEquals(DeepLink.Search("lake birds", "on_the_boat"), parser.parse("seero://s?q=lake+birds&category=on_the_boat"))
            assertEquals(DeepLink.Search(), parser.parse("seero://s"))
        }
        assertEquals(DeepLink.Booking("BRL-7K4M2X9P", "https://seero.eg/b/BRL-7K4M2X9P"), prod.parse("SEERO://b/brl-7k4m2x9p"))
        listOf(
            "seero://",
            "seero:///t/burullus-dawn",
            "seero://T/burullus-dawn",
            "seero://x/burullus-dawn",
            "seero://seero.eg/t/burullus-dawn",
            "seero://t",
            "seero://t/",
            "seero://t/Bad_Slug",
            "seero://t/a/b",
            "seero://evil.example/h/x",
            "seero:t/burullus-dawn",
            "seerox://t/burullus-dawn",
        ).forEach { assertUnknown(it) }
    }

    @Test
    fun `an install referrer names a trip - campaign or host - MDL-M2`() {
        assertEquals(DeepLink.Trip("burullus-dawn"), prod.parseInstallReferrer("slug=burullus-dawn"))
        assertEquals(DeepLink.Collection("all-in"), prod.parseInstallReferrer("collection=all-in"))
        assertEquals(DeepLink.Host("burullus-travels"), prod.parseInstallReferrer("host=burullus-travels"))
        assertEquals(DeepLink.Host("lake-days"), prod.parseInstallReferrer("utm_source=google-play&host=lake-days"))
        listOf(
            "",
            "utm_source=google-play&utm_medium=organic",
            "slug=Bad_Slug",
            "slug=a/b",
            "host=../x",
            "host=x?lang=en",
            "collection=",
            "q=felucca",
        ).forEach { assertEquals(DeepLink.Unknown, prod.parseInstallReferrer(it), "referrer $it") }
    }

    @Test
    fun `form decoding - MDL-M2`() {
        assertEquals("a b", formDecoded("a+b"))
        assertEquals("a+b", formDecoded("a%2Bb"))
        assertEquals("é", formDecoded("%C3%A9"))
        assertEquals("é", formDecoded("%c3%a9"))
        assertEquals("برلس", formDecoded("برلس"), "text already decoded stays itself")
        assertEquals("", formDecoded(""))
        listOf("%", "%4", "%G0", "%٣٣", "%C3", "%C3x", "%80").forEach { assertEquals(null, formDecoded(it), it) }
    }

    @Test
    fun `surrounding whitespace is not part of the link`() {
        assertTrip("burullus-dawn", "  https://seero.eg/t/burullus-dawn\n")
    }
}
