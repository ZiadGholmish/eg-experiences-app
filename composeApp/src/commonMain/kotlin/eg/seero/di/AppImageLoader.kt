package eg.seero.di

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import okio.Path.Companion.toPath
import org.koin.core.Koin

/**
 * The app's one image loader (MO-M3): Coil 3 with its disk cache at [cacheDirectory] (the platform's caches directory:
 * Android's `cacheDir/image_cache`, Coil's own default there, so photos already on disk stay; iOS's Caches directory,
 * not Coil's default temporary directory, which the system empties far more often) and [IMAGE_DISK_CACHE_BYTES] large.
 *
 * Coil serves a photo from disk without asking the server again (its default cache strategy does not follow
 * `Cache-Control`), so a trip photo once loaded shows with no signal. The booked trips' covers are loaded ahead into
 * this cache on every My trips sync (feature:mytrips' `TripPhotos`), which also keeps them recently used, so browsing
 * other trips does not push them out.
 */
internal fun appImageLoader(
    context: PlatformContext,
    cacheDirectory: String,
): ImageLoader =
    ImageLoader
        .Builder(context)
        .diskCache {
            DiskCache
                .Builder()
                .directory(cacheDirectory.toPath())
                .maxSizeBytes(IMAGE_DISK_CACHE_BYTES)
                .build()
        }.build()

/** Every `AsyncImage` in the app draws through the Koin-bound loader; set once at start, before the first frame. */
internal fun Koin.useAppImageLoader() {
    SingletonImageLoader.setSafe { get<ImageLoader>() }
}

/**
 * 200 MB. A booked trip's cover is a few hundred KB and a traveller has at most a page of upcoming bookings (MO-M3:
 * "sized for the booked trips"), so they take a few MB; the rest is room for browsing (Home, the trip pages) so it does
 * not evict them. Coil's own default on Android is 2% of the disk, capped at 250 MB.
 */
internal const val IMAGE_DISK_CACHE_BYTES = 200L * 1024 * 1024

/** The disk cache's directory name inside the platform's caches directory (Coil's default name on Android). */
const val IMAGE_CACHE_DIRECTORY = "image_cache"
