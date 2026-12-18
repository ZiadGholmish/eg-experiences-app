package eg.seero.feature.mytrips.data

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import eg.seero.feature.mytrips.model.MyBookingDto

/**
 * The booked trips' photos on disk (MO-M3): after every Upcoming read, each booking's cover is loaded into the app's
 * image disk cache, so My trips shows it with no signal even for a row never scrolled to. An interface so the view
 * model's and the launch sync's tests hand in a recording fake.
 */
internal fun interface TripPhotos {
    /** Loads [bookings]' covers into the disk cache in the background; never waited for. */
    fun keep(bookings: List<MyBookingDto>)

    companion object {
        /** Nothing loaded ahead (previews, tests about the list alone). */
        val None = TripPhotos {}
    }
}

/**
 * [TripPhotos] through the app's Coil [loader]: the exact URL the row draws ([MyBookingDto.trip]'s `cardImage.url`), as
 * the disk cache is keyed by it. A cover already on disk is read from there, not downloaded again, and that read keeps it
 * recently used, so browsing other trips does not push it out. Not into the memory cache: nothing is on screen for it.
 * The meeting point has no photo in the contract (`Booking.departure` is a `Place`), so only covers are kept.
 */
internal class CoilTripPhotos(
    private val loader: ImageLoader,
    private val context: PlatformContext,
) : TripPhotos {
    override fun keep(bookings: List<MyBookingDto>) {
        bookings.mapNotNull { it.trip?.cardImage?.url }.distinct().forEach { url ->
            loader.enqueue(
                ImageRequest
                    .Builder(context)
                    .data(url)
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    // Coil decodes every request; nothing draws this one, so a small decode keeps it cheap (review #8).
                    // The disk keeps the original bytes whatever the size, and the row decodes its own.
                    .size(DECODE_PX)
                    .build(),
            )
        }
    }
}

/** The decode size of a cover loaded only for the disk (px): small, as no one sees it. */
private const val DECODE_PX = 64
