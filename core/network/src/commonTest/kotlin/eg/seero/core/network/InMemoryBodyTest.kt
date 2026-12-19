package eg.seero.core.network

import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class InMemoryBodyTest {
    @Test
    fun `a form larger than a channel holds comes out whole - the same bytes and boundary as streamed`() =
        runTest {
            // Above a camera photo's compressed size, and above what a byte channel buffers before its writer waits.
            val photo = ByteArray(PHOTO_BYTES) { (it * PRIME).toByte() }
            val form =
                MultiPartFormDataContent(
                    formData {
                        append(
                            "photo",
                            photo,
                            Headers.build {
                                append(HttpHeaders.ContentType, ContentType.Image.JPEG.toString())
                                append(HttpHeaders.ContentDisposition, "filename=\"photo.jpg\"")
                            },
                        )
                    },
                )

            val body = form.inMemory()

            assertEquals(form.contentType, body.contentType, "the boundary is the form's")
            assertContentEquals(form.toByteArray(), body.bytes())
            assertEquals(body.bytes().size.toLong(), body.contentLength)
        }

    private companion object {
        const val PHOTO_BYTES = 3 * 1024 * 1024
        const val PRIME = 31
    }
}
