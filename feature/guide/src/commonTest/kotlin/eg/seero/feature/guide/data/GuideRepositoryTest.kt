package eg.seero.feature.guide.data

import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.auth.DeviceIdSource
import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.apiHttpClient
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.testing.TEST_BASE_URL
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.guide.model.CreateGuideProfileRequest
import eg.seero.feature.guide.model.UpdateGuideProfileRequest
import eg.seero.feature.guide.presentation.GuideFormViewModel
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The guide's routes (MG-B1, openapi tag `guide`) through the app's real client on a MockEngine, payloads built from
 * the contract's `GuideProfile` schema (it has no example): NOT_FOUND as "no profile yet", create then a refresh of the
 * sign-in so the token carries GUIDE, CONFLICT on create read as the existing profile, PATCH with only the fields set,
 * the photo as a named JPEG part, the days and a new code, and `GUIDE_SUSPENDED` kept as the error's reason.
 */
class GuideRepositoryTest {
    private class MemoryStore : SessionStore {
        var session: StoredSession? = null

        override suspend fun read() = session

        override suspend fun write(session: StoredSession?) {
            this.session = session
        }
    }

    private val requests = mutableListOf<HttpRequestData>()
    private val bodies = mutableListOf<String>()
    private val store = MemoryStore()

    private suspend fun setUp(
        answer: suspend (HttpRequestData) -> Pair<HttpStatusCode, String>,
    ): Pair<DefaultGuideRepository, AuthSession> {
        val session = AuthSession(store)
        session.signedIn(TOKENS, accountName = "Menna Hassan", profileComplete = true, providers = listOf("google"))
        val client =
            apiHttpClient(
                engine =
                    MockEngine { request ->
                        requests += request
                        bodies += request.body.toByteArray().decodeToString()
                        val (status, body) = answer(request)
                        respond(body, status, headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
                    },
                config = ApiConfig(baseUrl = TEST_BASE_URL, isDebug = false),
                languageTagProvider = { "ar" },
                session = session,
                deviceIds = DeviceIdSource { "device" },
            )
        return DefaultGuideRepository(GuideApiService(client), session) to session
    }

    private val HttpRequestData.path get() = url.encodedPath.removePrefix("/api/v1/")

    @Test
    fun `no profile yet - NOT_FOUND reads as none`() =
        runTest {
            val (repository, _) = setUp { HttpStatusCode.NotFound to error("NOT_FOUND") }
            assertFalse(repository.known)

            val result = repository.load()

            assertNull(assertIs<AppResult.Success<*>>(result).data)
            // An answer, unlike the empty memory of a recreated process: the form may start a new profile.
            assertTrue(repository.known)
            assertEquals(HttpMethod.Get, requests.single().method)
            assertEquals("me/guide", requests.single().path)
        }

    @Test
    fun `the account's phone comes from getMe - a failure is none`() =
        runTest {
            var fail = false
            val (repository, _) =
                setUp {
                    if (fail) {
                        HttpStatusCode.InternalServerError to error("INTERNAL")
                    } else {
                        HttpStatusCode.OK to """{"success":true,"data":{"id":"$ACCOUNT_ID","name":"Menna Hassan",""" +
                            """"phone":"01012345678","locale":"ar","providers":["google"],"profileComplete":true},"error":null}"""
                    }
                }

            assertEquals("01012345678", repository.accountPhone())
            assertEquals(HttpMethod.Get, requests.single().method)
            assertEquals("me", requests.single().path)
            fail = true
            assertNull(repository.accountPhone())
        }

    @Test
    fun `create posts the profile - then refreshes the sign-in so later requests carry GUIDE`() =
        runTest {
            val (repository, _) =
                setUp { request ->
                    if (request.path == "auth/refresh") HttpStatusCode.OK to REFRESHED else HttpStatusCode.Created to PROFILE
                }

            val result = repository.create(CreateGuideProfileRequest("Menna Hassan", "01012345678", "Alexandria", listOf("ar", "en")))
            repository.load()

            val profile = assertIs<AppResult.Success<*>>(result).data
            assertNotNull(profile)
            assertEquals(listOf("me/guide", "auth/refresh", "me/guide"), requests.map { it.path })
            val body = Json.parseToJsonElement(bodies.first()).jsonObject
            assertEquals(setOf("name", "phone", "city", "languages"), body.keys, "no bio when none was written")
            assertEquals("Bearer at", requests.first().headers[HttpHeaders.Authorization])
            assertEquals("Bearer at2", requests.last().headers[HttpHeaders.Authorization])
            assertEquals("K7Q2MX", repository.profile.first()?.inviteCode)
        }

    @Test
    fun `a profile already there - CONFLICT on create reads it and counts as created`() =
        runTest {
            val (repository, _) =
                setUp { request ->
                    when {
                        request.path == "auth/refresh" -> HttpStatusCode.OK to REFRESHED
                        request.method == HttpMethod.Post -> HttpStatusCode.Conflict to error("CONFLICT")
                        else -> HttpStatusCode.OK to PROFILE
                    }
                }

            val result = repository.create(CreateGuideProfileRequest("Menna", "01012345678", "Alexandria", listOf("ar")))

            assertIs<AppResult.Success<*>>(result)
            assertEquals(listOf("me/guide", "me/guide", "auth/refresh"), requests.map { it.path })
        }

    @Test
    fun `create refused - no refresh`() =
        runTest {
            val (repository, _) = setUp { HttpStatusCode.Forbidden to error("FORBIDDEN") }

            val result = repository.create(CreateGuideProfileRequest("Menna", "01012345678", "Alexandria", listOf("ar")))

            assertEquals(ApiErrorCodes.FORBIDDEN, ((result as AppResult.Failure).error as AppError.Api).code)
            assertEquals(listOf("me/guide"), requests.map { it.path })
        }

    @Test
    fun `an edit sends only the fields set - an empty bio as empty`() =
        runTest {
            val (repository, _) = setUp { HttpStatusCode.OK to PROFILE }

            repository.update(UpdateGuideProfileRequest(city = "Rashid", bio = ""))

            assertEquals(HttpMethod.Patch, requests.single().method)
            assertEquals("""{"city":"Rashid","bio":""}""", bodies.single())
        }

    @Test
    fun `the photo goes as one named JPEG part`() =
        runTest {
            val (repository, _) = setUp { HttpStatusCode.OK to PROFILE }

            repository.setPhoto(byteArrayOf(0xFF.toByte(), 0xD8.toByte()))

            val request = requests.single()
            assertEquals(HttpMethod.Put, request.method)
            assertEquals("me/guide/photo", request.path)
            assertTrue(assertNotNull(request.body.contentType).match(ContentType.MultiPart.FormData))
            // In memory, not streamed: Darwin's stream pump froze the app on iOS (core:network's inMemory).
            assertIs<OutgoingContent.ByteArrayContent>(request.body)
            val part =
                bodies
                    .single()
                    .split("Content-Disposition:")
                    .drop(1)
                    .single()
            assertTrue("name=photo" in part, part)
            assertTrue("filename=\"photo.jpg\"" in part, part)
            assertTrue("Content-Type: image/jpeg" in part, part)
        }

    @Test
    fun `days - a removed photo - a new code go to their routes`() =
        runTest {
            val (repository, _) = setUp { HttpStatusCode.OK to PROFILE }

            repository.setUnavailableDays(listOf(LocalDate(2026, 12, 12), LocalDate(2026, 12, 25)))
            repository.removePhoto()
            repository.rotateInviteCode()

            assertEquals(
                listOf(
                    HttpMethod.Put to "me/guide/unavailable-days",
                    HttpMethod.Delete to "me/guide/photo",
                    HttpMethod.Post to "me/guide/invite-code",
                ),
                requests.map { it.method to it.path },
            )
            assertEquals("""{"days":["2026-12-12","2026-12-25"]}""", bodies.first())
        }

    @Test
    fun `a suspended guide's FORBIDDEN keeps its reason`() =
        runTest {
            val (repository, _) = setUp { HttpStatusCode.Forbidden to error("FORBIDDEN", ApiErrorReasons.GUIDE_SUSPENDED) }

            val error = (repository.load() as AppResult.Failure).error as AppError.Api

            assertEquals(ApiErrorCodes.FORBIDDEN, error.code)
            assertEquals(ApiErrorReasons.GUIDE_SUSPENDED, error.reason)
        }

    @Test
    fun `the profile goes with the sign-in`() =
        runTest {
            val (repository, session) = setUp { HttpStatusCode.OK to PROFILE }
            repository.load()
            assertNotNull(repository.current)

            session.clear()

            assertNull(repository.profile.first())
            assertNull(repository.current)
        }

    /**
     * Review #1: account A reads its profile, signs out, and B signs in, with no screen collecting in between (A left the
     * guide page before signing out). B's pages never start from A's profile, and B's edit is worked out against B's.
     */
    @Test
    fun `A then sign-out then B with nothing collecting - B never sees A's profile and an edit diffs against B's`() =
        runViewModelTest {
            var account = "A"
            val (repository, session) =
                setUp { request ->
                    when {
                        account == "A" -> HttpStatusCode.OK to PROFILE
                        request.method == HttpMethod.Patch -> HttpStatusCode.OK to PROFILE_B.replace("Rashid", "Alexandria")
                        else -> HttpStatusCode.OK to PROFILE_B
                    }
                }
            repository.load()
            assertEquals("Menna Hassan", repository.current?.name)

            session.clear()
            account = "B"
            session.signedIn(TOKENS, accountName = "Omar Adel", profileComplete = true, providers = listOf("google"))

            assertNull(repository.current)
            assertFalse(repository.known)
            assertNull(repository.profile.first())

            val form = GuideFormViewModel(repository)
            assertTrue(form.uiState.value.loading)
            val loaded = form.uiState.first { !it.loading }
            assertEquals("Omar Adel", loaded.name)
            assertEquals("Rashid", loaded.city)
            form.setCity("Alexandria")
            form.save()
            form.uiState.first { it.done }

            val patch = requests.indices.single { requests[it].method == HttpMethod.Patch }
            // Only the city: a diff against A's profile would also send B's name, phone and languages, which differ.
            assertEquals(setOf("city"), Json.parseToJsonElement(bodies[patch]).jsonObject.keys)
            assertEquals("Omar Adel", repository.current?.name)
        }

    @Test
    fun `the hook started at launch clears the kept profile on every sign-out`() =
        runTest {
            val session = AuthSession(store)
            session.signedIn(TOKENS, accountName = "Menna Hassan", profileComplete = true, providers = listOf("google"))
            val repository = FakeGuideRepository(FakeGuideRepository.profile())
            GuideSignOut(session, repository).start(backgroundScope)
            runCurrent()
            assertEquals(0, repository.clears)

            session.clear()
            runCurrent()

            assertEquals(1, repository.clears)
            assertNull(repository.current)
        }

    @Test
    fun `an answer that comes back after the sign-in changed is not kept`() =
        runTest {
            var session: AuthSession? = null
            val (repository, signedIn) =
                setUp {
                    // The sign-out, and the next sign-in, land while the read is on the wire.
                    session?.clear()
                    session?.signedIn(TOKENS, accountName = "Omar Adel", profileComplete = true, providers = listOf("google"))
                    HttpStatusCode.OK to PROFILE
                }
            session = signedIn

            assertIs<AppResult.Success<*>>(repository.load())

            assertNull(repository.current)
            assertFalse(repository.known)
        }

    private fun error(
        code: String,
        reason: String? = null,
    ): String {
        val reasonField = reason?.let { ""","reason":"$it"""" }.orEmpty()
        return """{"success":false,"data":null,"error":{"code":"$code","message":"…"$reasonField}}"""
    }

    private companion object {
        val TOKENS = AuthTokens("at", "2099-10-13T10:15:00+03:00", "rt", "2099-11-12T10:00:00+03:00")

        const val REFRESHED =
            """{"success":true,"data":{"accessToken":"at2","accessTokenExpiresAt":"2099-10-13T10:30:00Z","refreshToken":"rt2",""" +
                """"refreshTokenExpiresAt":"2099-11-13T10:00:00Z","roles":["CUSTOMER","GUIDE"]}}"""

        /** Another account's profile: name, phone, city, languages and code all differ from [PROFILE]'s. */
        const val PROFILE_B =
            """{"success":true,"data":{"id":"0b6d1f3e-8a2c-4e1b-9c55-7d2e4f6a8b10","name":"Omar Adel","phone":"01198765432",""" +
                """"city":"Rashid","languages":["ar"],"bio":null,"photo":null,"inviteCode":"P3LX9Q","unavailableDays":[],""" +
                """"createdAt":"2026-12-09T08:00:00Z"},"error":null}"""

        /** openapi `GuideProfileEnvelope`, every field of `GuideProfile` set. */
        const val ACCOUNT_ID = "0b8e3c1a-7d2f-4e9a-8c41-5f6a2b9d0e17"
        const val PROFILE =
            """{"success":true,"data":{"id":"5f0c7a52-3c1e-4c55-9d0b-2f3c8e1a7b44","name":"Menna Hassan","phone":"01012345678",""" +
                """"city":"Alexandria","languages":["ar","en"],"bio":"Guiding since 2018.",""" +
                """"photo":{"url":"https://cdn.seero.eg/g/1.jpg","width":800,"height":800,"lqip":"data:image/jpeg;base64,AA==",""" +
                """"variants":[{"url":"https://cdn.seero.eg/g/1-390.webp","width":390,"format":"webp"}]},""" +
                """"inviteCode":"K7Q2MX","unavailableDays":["2026-12-12"],"createdAt":"2026-12-08T10:00:00Z"},"error":null}"""
    }
}
