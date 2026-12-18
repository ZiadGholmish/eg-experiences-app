package eg.seero.core.network.version

/**
 * An app's store version as the contract reads it (openapi `AppVersion`, MU-B1): `MAJOR.MINOR[.PATCH]`, the patch 0
 * when left out, a `-pre-release` or `+build` suffix accepted and ignored. Compared part by part as numbers, as the
 * server compares them, so the app and the server never disagree on whether a build is below a minimum.
 */
data class StoreVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<StoreVersion> {
    override fun compareTo(other: StoreVersion): Int = compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })

    /** `MAJOR.MINOR.PATCH`, what the app sends as `X-App-Version`. */
    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        // The local and dev flavors add `-local` / `-dev` to the version name; the contract ignores such a suffix.
        private val FORMAT = Regex("""^(\d{1,9})\.(\d{1,9})(?:\.(\d{1,9}))?(?:[-+].*)?$""")

        /** [text] as a version, or null when it is not one (blank, garbled): such a value is never sent or compared. */
        fun parse(text: String?): StoreVersion? {
            val match = text?.trim()?.let(FORMAT::matchEntire) ?: return null
            val (major, minor, patch) = match.destructured
            return StoreVersion(major.toInt(), minor.toInt(), patch.ifEmpty { "0" }.toInt())
        }
    }
}
