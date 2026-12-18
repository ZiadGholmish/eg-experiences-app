package eg.seero.core.common.text

import kotlin.test.Test
import kotlin.test.assertEquals

class CodePointsTest {
    @Test
    fun `plain text counts its characters`() {
        assertEquals(0, "".codePointLength())
        assertEquals(5, "hello".codePointLength())
        assertEquals(5, "أطفال".codePointLength())
        assertEquals(3, "a\nb".codePointLength())
    }

    @Test
    fun `a character outside the basic plane counts once`() {
        // "😀" is two UTF-16 units, one code point.
        assertEquals(2, "😀".length)
        assertEquals(1, "😀".codePointLength())
        assertEquals(4, "hi😀!".codePointLength())
    }

    @Test
    fun `a lone surrogate counts once`() {
        assertEquals(1, "\uD83D".codePointLength())
        assertEquals(2, "\uDE00a".codePointLength())
        assertEquals(2, "a\uD83D".codePointLength())
    }
}
