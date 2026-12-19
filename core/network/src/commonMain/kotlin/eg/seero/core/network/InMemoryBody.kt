package eg.seero.core.network

import io.ktor.http.content.ByteArrayContent
import io.ktor.http.content.OutgoingContent
import io.ktor.utils.io.readRemaining
import io.ktor.utils.io.writer
import kotlinx.coroutines.coroutineScope
import kotlinx.io.readByteArray

/**
 * This body (a multipart form) written out whole, as one [ByteArrayContent] with the same content type (so the
 * boundary is kept). Send an upload with it, never the streamed content itself.
 *
 * Why (guide photo fix, 2026-12-19): Ktor's Darwin engine (3.1.1, and still on Ktor's main) sends any body but a byte
 * array through a bound NSStream pair whose pump waits for buffer space with `while (!hasSpaceAvailable) yield()` on
 * the engine's `Dispatchers.Unconfined`, that is on the thread that made the call: Main, for a view model. There
 * `yield()` returns at once, so the main thread spins for the whole upload, and when the server answers before reading
 * the body (a proxy's 413) the stream never drains: the app froze until the request timeout. A byte array goes as
 * `NSData`, with no pump. The photos are already in memory, so holding the form once more costs about a photo's size.
 */
suspend fun OutgoingContent.WriteChannelContent.inMemory(): OutgoingContent.ByteArrayContent =
    coroutineScope {
        // The writer runs alongside the read: a channel holds only so much, so writing it all first would wait forever.
        val bytes = writer { writeTo(channel) }.channel.readRemaining().readByteArray()
        ByteArrayContent(bytes, contentType)
    }
