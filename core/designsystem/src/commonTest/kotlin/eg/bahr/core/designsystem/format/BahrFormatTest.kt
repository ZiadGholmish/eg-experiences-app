package eg.bahr.core.designsystem.format

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Carries over the old `MoneyFormatterTest` and the `m:ss` cases of `HoldCountdownTest`, adapted
 * to the handoff format: whole-EGP `Long` amounts (openapi `Money.amount` is int64) and `mm:ss`.
 */
class BahrFormatTest {
    @Test
    fun `whole pounds carry no decimal part`() {
        // The design shows "450 EGP", not "450.00 EGP".
        assertEquals("450 EGP", BahrFormat.egp(450, arabic = false))
    }

    @Test
    fun `thousands are grouped`() {
        assertEquals("6,300 EGP", BahrFormat.egp(6_300, arabic = false))
        assertEquals("1,234,567 EGP", BahrFormat.egp(1_234_567, arabic = false))
    }

    @Test
    fun `a count is plain western digits and grouped past a thousand`() {
        assertEquals("0", BahrFormat.count(0))
        assertEquals("12", BahrFormat.count(12))
        assertEquals("1,234", BahrFormat.count(1_234))
    }

    @Test
    fun `amounts beyond the Int range are grouped too`() {
        // The contract's amount is int64; the handoff's Int signature would have overflowed here.
        assertEquals("3,000,000,000 EGP", BahrFormat.egp(3_000_000_000, arabic = false))
    }

    @Test
    fun `a refund reads as negative`() {
        assertEquals("-450 EGP", BahrFormat.egp(-450, arabic = false))
        // The sign is not part of a digit group: never "-,450".
        assertEquals("-1,450 EGP", BahrFormat.egp(-1_450, arabic = false))
    }

    @Test
    fun `arabic uses the localized currency symbol with western digits`() {
        assertEquals("450 ج.م", BahrFormat.egp(450, arabic = true))
        assertEquals("6,300 ج.م", BahrFormat.money(6_300, "EGP", arabic = true))
    }

    @Test
    fun `exact money shows piastres only when there are some`() {
        assertEquals("450 EGP", BahrFormat.money(450, 45_000, "EGP", arabic = false))
        assertEquals("1,250.50 EGP", BahrFormat.money(1_251, 125_050, "EGP", arabic = false))
        assertEquals("0.05 ج.م", BahrFormat.money(0, 5, "EGP", arabic = true))
        assertEquals("0 EGP", BahrFormat.money(0, 0, "EGP", arabic = false))
    }

    @Test
    fun `exact money without piastres falls back to whole pounds`() {
        // A server before M3-B3b sends no amountPiastres.
        assertEquals("1,800 EGP", BahrFormat.money(1_800, null, "EGP", arabic = false))
    }

    @Test
    fun `a negative exact amount keeps its sign inside a left to right isolate`() {
        assertEquals("⁦-202.50⁩ ج.م", BahrFormat.money(-203, -20_250, "EGP", arabic = true))
        assertEquals("⁦-1,450⁩ EGP", BahrFormat.money(-1_450, -145_000, "EGP", arabic = false))
        assertEquals("⁦-0.50⁩ EGP", BahrFormat.money(-1, -50, "EGP", arabic = false))
        assertEquals("⁦-40⁩ EGP", BahrFormat.money(-40, null, "EGP", arabic = false))
    }

    /**
     * M3-M15: the same figures as the server's `toPoundsLabel` (bahr-be `MoneyFormatTest`), row for row, so a price
     * reads the same in the app as on the trip page and in the confirmation texts. The one intended difference: a
     * negative figure is wrapped in a left to right isolate here (the server leaves direction to its page).
     */
    @Test
    fun `exact money prints as the server's toPoundsLabel in both languages`() {
        val serverTable =
            listOf(
                45_000L to "450",
                630_000L to "6,300",
                45_050L to "450.50",
                45_005L to "450.05",
                123_456_789L to "1,234,567.89",
                0L to "0",
                -45_000L to "⁦-450⁩",
                -5L to "⁦-0.05⁩",
            )
        serverTable.forEach { (piastres, figure) ->
            // `amount` is roughly the server's whole pounds; with piastres present it is never read.
            val wholePounds = (piastres + HALF_POUND).floorDiv(PIASTRES_PER_POUND)
            assertEquals("$figure EGP", BahrFormat.money(wholePounds, piastres, "EGP", arabic = false))
            assertEquals("$figure ج.م", BahrFormat.money(wholePounds, piastres, "EGP", arabic = true))
        }
    }

    @Test
    fun `an older server's whole pounds print as before in both languages`() {
        assertEquals("6,300 EGP", BahrFormat.money(6_300, null, "EGP", arabic = false))
        assertEquals("6,300 ج.م", BahrFormat.money(6_300, null, "EGP", arabic = true))
    }

    @Test
    fun `a percentage has at most two decimals and no trailing zero`() {
        assertEquals("15", BahrFormat.percent(15.0))
        assertEquals("12.5", BahrFormat.percent(12.5))
        assertEquals("7.25", BahrFormat.percent(7.25))
        assertEquals("0", BahrFormat.percent(0.0))
        assertEquals("33.33", BahrFormat.percent(33.333))
    }

    @Test
    fun `a currency other than EGP shows its code instead of a guessed symbol`() {
        assertEquals("450 USD", BahrFormat.money(450, "USD", arabic = true))
    }

    @Test
    fun `times are 24 hour and zero padded`() {
        assertEquals("05:00", BahrFormat.time(LocalTime(5, 0)))
        assertEquals("22:07", BahrFormat.time(LocalTime(22, 7)))
    }

    @Test
    fun `a time range is isolated left-to-right so RTL text cannot reverse it`() {
        assertEquals("\u206605:00 → 22:00\u2069", BahrFormat.timeRange(LocalTime(5, 0), LocalTime(22, 0)))
    }

    @Test
    fun `countdown formats as zero padded minutes and seconds`() {
        assertEquals("14:59", BahrFormat.countdown(14 * 60 + 59))
        assertEquals("09:30", BahrFormat.countdown(9 * 60 + 30))
        assertEquals("00:05", BahrFormat.countdown(5))
        assertEquals("00:00", BahrFormat.countdown(0))
    }

    @Test
    fun `a negative countdown clamps to zero`() {
        // A device clock running fast must never show "-1:59".
        assertEquals("00:00", BahrFormat.countdown(-119))
    }

    // The words come from core:localization at runtime (BahrFormatResourcesTest checks those); here
    // they are fixed, to test the ordering, the indexing and the digits.
    private val english =
        BahrFormat.DateNames(
            weekdays = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"),
            months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"),
        )
    private val arabic =
        BahrFormat.DateNames(
            weekdays = listOf("الاتنين", "التلات", "الأربع", "الخميس", "الجمعة", "السبت", "الحد"),
            months =
                listOf(
                    "يناير",
                    "فبراير",
                    "مارس",
                    "أبريل",
                    "مايو",
                    "يونيو",
                    "يوليو",
                    "أغسطس",
                    "سبتمبر",
                    "أكتوبر",
                    "نوفمبر",
                    "ديسمبر",
                ),
        )

    @Test
    fun `dates use western digits in both languages`() {
        val date = LocalDate(2026, 10, 17) // a Saturday
        assertEquals("Sat 17\u00A0Oct", BahrFormat.date(date, english))
        assertEquals("السبت 17\u00A0أكتوبر", BahrFormat.date(date, arabic))
    }

    @Test
    fun `the date card lines and the review date`() {
        val monday = LocalDate(2026, 1, 5)
        assertEquals("Mon", BahrFormat.weekday(monday, english))
        assertEquals("5\u00A0Jan", BahrFormat.dayMonth(monday, english))
        val sunday = LocalDate(2026, 12, 27)
        assertEquals("الحد", BahrFormat.weekday(sunday, arabic))
        assertEquals("27\u00A0ديسمبر", BahrFormat.dayMonth(sunday, arabic))
        assertEquals("21\u00A0Sep 2026", BahrFormat.dayMonthYear(LocalDate(2026, 9, 21), english))
        assertEquals("21\u00A0سبتمبر 2026", BahrFormat.dayMonthYear(LocalDate(2026, 9, 21), arabic))
        assertEquals("Sep\u00A02026", BahrFormat.monthYear(LocalDate(2026, 9, 21), english))
        assertEquals("سبتمبر\u00A02026", BahrFormat.monthYear(LocalDate(2026, 9, 21), arabic))
    }

    @Test
    fun `names that have not loaded yet show the ISO date instead of failing`() {
        val none = BahrFormat.DateNames(emptyList(), emptyList())
        val date = LocalDate(2026, 10, 17)
        assertEquals("2026-10-17", BahrFormat.date(date, none))
        assertEquals("2026-10-17", BahrFormat.weekday(date, none))
        assertEquals("2026-10-17", BahrFormat.dayMonth(date, none))
        assertEquals("2026-10-17", BahrFormat.dayMonthYear(date, none))
        assertEquals("2026-10-17", BahrFormat.monthYear(date, none))
    }

    @Test
    fun `ratings have one decimal and western digits`() {
        assertEquals("4.8", BahrFormat.rating(4.8))
        assertEquals("5.0", BahrFormat.rating(5.0))
        assertEquals("4.7", BahrFormat.rating(4.66))
    }

    @Test
    fun `ltr wraps text in an isolate`() {
        assertEquals("\u206605:00 → 22:00\u2069", BahrFormat.ltr("05:00 → 22:00"))
    }

    @Test
    fun `booking reference alphabet has no look-alike characters`() {
        listOf('0', 'O', '1', 'I').forEach { assertTrue(it !in BahrFormat.REF_ALPHABET) }
    }

    @Test
    fun `a video's duration reads as a player prints it and left to right`() {
        assertEquals(BahrFormat.ltr("0:08"), BahrFormat.duration(8))
        assertEquals(BahrFormat.ltr("1:05"), BahrFormat.duration(65))
        assertEquals(BahrFormat.ltr("1:02:03"), BahrFormat.duration(3723))
        assertEquals(BahrFormat.ltr("0:00"), BahrFormat.duration(-4))
    }

    private companion object {
        const val PIASTRES_PER_POUND = 100L
        const val HALF_POUND = 50L
    }
}
