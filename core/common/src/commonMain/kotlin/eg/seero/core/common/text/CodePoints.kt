package eg.seero.core.common.text

/**
 * The text's length in Unicode code points, the unit the contract's text limits are counted in (MN-B1: a booking's note
 * is "at most 500 characters (Unicode code points)"). `String.length` counts UTF-16 units, so an emoji or another
 * character outside the Basic Multilingual Plane would count twice and the app would refuse a note the server takes.
 * A lone surrogate counts as one, as the JVM's `codePointCount` does.
 *
 * Callers: feature:booking's note to the host, feature:host-workspace's note on a manual booking.
 */
fun String.codePointLength(): Int {
    var count = 0
    var i = 0
    while (i < length) {
        val pair = this[i].isHighSurrogate() && i + 1 < length && this[i + 1].isLowSurrogate()
        i += if (pair) 2 else 1
        count++
    }
    return count
}
