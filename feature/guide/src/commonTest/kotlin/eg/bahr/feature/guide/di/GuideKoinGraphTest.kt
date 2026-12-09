package eg.bahr.feature.guide.di

import eg.bahr.core.common.auth.SessionStore
import eg.bahr.core.common.auth.StoredSession
import eg.bahr.core.network.auth.AuthSession
import eg.bahr.core.testing.runKoinGraphTest
import eg.bahr.feature.guide.presentation.GuideDaysViewModel
import eg.bahr.feature.guide.presentation.GuideFormViewModel
import eg.bahr.feature.guide.presentation.GuideViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import org.koin.dsl.module
import kotlin.test.Test

/** The Koin graph the guide pages run on: `guideModule` with only what core:network provides stubbed. */
class GuideKoinGraphTest {
    @Test
    fun `every guide binding resolves`() =
        runKoinGraphTest(
            listOf(
                guideModule,
                module {
                    single { AuthSession(NoSessionStore) }
                    // The guide routes; the page's first read gets a 404 here (no profile yet).
                    single { HttpClient(MockEngine { respondError(HttpStatusCode.NotFound) }) }
                },
            ),
        ) { koin ->
            koin.get<GuideViewModel>()
            koin.get<GuideFormViewModel>()
            koin.get<GuideDaysViewModel>()
        }
}

private object NoSessionStore : SessionStore {
    override suspend fun read(): StoredSession? = null

    override suspend fun write(session: StoredSession?) = Unit
}
