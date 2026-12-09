package eg.bahr.feature.guide.data

import eg.bahr.core.common.result.AppResult
import eg.bahr.core.network.callApi
import eg.bahr.feature.guide.model.CreateGuideProfileRequest
import eg.bahr.feature.guide.model.GuideProfileDto
import eg.bahr.feature.guide.model.GuideUnavailableDaysRequest
import eg.bahr.feature.guide.model.UpdateGuideProfileRequest
import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.delete
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders

/**
 * The guide's own routes (MG-B1, openapi tag `guide`), signed in (core:network's session adds the token). None needs
 * the `GUIDE` role in the token: only a signed-in one.
 */
internal class GuideApiService(
    private val client: HttpClient,
) {
    /** `getMyGuideProfile`: NOT_FOUND while the account has none. */
    suspend fun profile(): AppResult<GuideProfileDto> = callApi { client.get(PATH) }

    /** `createMyGuideProfile` (201). */
    suspend fun create(request: CreateGuideProfileRequest): AppResult<GuideProfileDto> = callApi { client.post(PATH) { setBody(request) } }

    /** `updateMyGuideProfile`: only the fields set in [request] change. */
    suspend fun update(request: UpdateGuideProfileRequest): AppResult<GuideProfileDto> = callApi { client.patch(PATH) { setBody(request) } }

    /**
     * `setMyGuidePhoto`: one `photo` part, a JPEG compressed on the device. The file name is what makes the server read
     * the part as a file rather than a text field.
     */
    suspend fun setPhoto(jpeg: ByteArray): AppResult<GuideProfileDto> =
        callApi {
            client.put("$PATH/photo") {
                // A photo on a slow mobile link takes longer than a JSON call's limit.
                timeout { requestTimeoutMillis = UPLOAD_TIMEOUT_MILLIS }
                setBody(
                    MultiPartFormDataContent(
                        formData {
                            append(
                                PHOTO_PART,
                                jpeg,
                                Headers.build {
                                    append(HttpHeaders.ContentType, ContentType.Image.JPEG.toString())
                                    append(HttpHeaders.ContentDisposition, "filename=\"$PHOTO_FILE\"")
                                },
                            )
                        },
                    ),
                )
            }
        }

    /** `removeMyGuidePhoto`. */
    suspend fun removePhoto(): AppResult<GuideProfileDto> = callApi { client.delete("$PATH/photo") }

    /** `setMyGuideUnavailableDays`: the whole new list. */
    suspend fun setUnavailableDays(request: GuideUnavailableDaysRequest): AppResult<GuideProfileDto> =
        callApi { client.put("$PATH/unavailable-days") { setBody(request) } }

    /** `rotateMyGuideInviteCode`. */
    suspend fun rotateInviteCode(): AppResult<GuideProfileDto> = callApi { client.post("$PATH/invite-code") }

    companion object {
        const val PATH = "me/guide"
        const val PHOTO_PART = "photo"
        const val PHOTO_FILE = "photo.jpg"

        /** One minute: a ~0.5 MB photo at a weak 3G rate, with room to spare. */
        const val UPLOAD_TIMEOUT_MILLIS = 60_000L
    }
}
