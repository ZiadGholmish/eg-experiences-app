package eg.seero.feature.hostworkspace.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.hostworkspace.data.FakeHostWorkspaceRepository
import eg.seero.feature.hostworkspace.data.SAMPLE_GROUP_LINK
import eg.seero.feature.hostworkspace.data.apiError
import eg.seero.feature.hostworkspace.data.sampleDeparture
import eg.seero.feature.hostworkspace.data.sampleGroupLink
import eg.seero.feature.hostworkspace.model.HostDepartureStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * MW2-M1: the WhatsApp group link of one of the host's dates. Saved only when it is an invite link (checked like the
 * server), the same link again asks nothing, a replacement says it must be sent again; removed after a confirm, on any
 * date; sent with one Idempotency-Key per press, the same key on "Try again" after no answer and never again after a
 * clear one; the manifest read again after every send and removal. Problems from the code and reason only.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HostGroupLinkTest {
    private fun TestScope.viewModel(repository: FakeHostWorkspaceRepository): HostDepartureViewModel {
        var keys = 0
        val clock =
            object : Clock {
                override fun now(): Instant = START + testScheduler.currentTime.milliseconds
            }
        return HostDepartureViewModel("d1", repository, clock, newKey = { "key-${++keys}" }).also { runCurrent() }
    }

    private fun withLink(status: String = HostDepartureStatus.OPEN) =
        FakeHostWorkspaceRepository(departure = { AppResult.Success(sampleDeparture(status = status, groupLink = sampleGroupLink())) })

    // ---------- save ----------

    @Test
    fun `a pasted invite link is saved in its canonical form and the manifest shows it`() =
        runViewModelTest {
            val repository = FakeHostWorkspaceRepository()
            val vm = viewModel(repository)
            vm.openGroupLink()
            assertFalse(assertNotNull(vm.uiState.value.groupLink.editor).replacing)
            vm.onGroupLinkPasted("  HTTP://Chat.WhatsApp.com/invite/AbCdEfGhIjKlMnOpQrStUv/?mode=r_c \n")
            vm.saveGroupLink()
            runCurrent()

            assertEquals(listOf(SAMPLE_GROUP_LINK), repository.groupLinksSaved)
            val state = vm.uiState.value
            assertNull(state.groupLink.editor)
            assertEquals(SAMPLE_GROUP_LINK, state.departure?.groupLink?.url)
            assertEquals(ManifestNotice.GroupLinkSaved(replaced = false), state.notice)
        }

    @Test
    fun `a link that is not a group invite is refused on the device and nothing is sent`() =
        runViewModelTest {
            val repository = FakeHostWorkspaceRepository()
            val vm = viewModel(repository)
            vm.openGroupLink()
            listOf(
                "https://chat.whatsapp.com.example/AbCdEfGhIjKlMnOpQrStUv",
                "https://chat.whatsapp.com@example.com/AbCdEfGhIjKlMnOpQrStUv",
                "https://wa.me/201066312210",
            ).forEach { link ->
                vm.onGroupLinkInput(link)
                vm.saveGroupLink()
                assertEquals(
                    GroupLinkProblem.Invalid,
                    vm.uiState.value.groupLink.editor
                        ?.problem,
                )
            }
            runCurrent()
            assertTrue(repository.groupLinksSaved.isEmpty())
            // Typing again clears the complaint.
            vm.onGroupLinkInput("https://chat.whatsapp.com/")
            assertNull(
                vm.uiState.value.groupLink.editor
                    ?.problem,
            )
        }

    @Test
    fun `an empty clipboard says there is nothing to paste and keeps the field`() =
        runViewModelTest {
            val vm = viewModel(FakeHostWorkspaceRepository())
            vm.openGroupLink()
            vm.onGroupLinkInput("https://chat")
            vm.onGroupLinkPasted(null)
            val editor = assertNotNull(vm.uiState.value.groupLink.editor)
            assertEquals(GroupLinkProblem.NothingToPaste, editor.problem)
            assertEquals("https://chat", editor.input)
        }

    @Test
    fun `the same link again asks nothing - another one replaces it and says to send it again`() =
        runViewModelTest {
            val repository = withLink()
            val vm = viewModel(repository)
            vm.openGroupLink()
            assertTrue(assertNotNull(vm.uiState.value.groupLink.editor).replacing)
            vm.onGroupLinkInput("https://chat.whatsapp.com/AbCdEfGhIjKlMnOpQrStUv/")
            vm.saveGroupLink()
            runCurrent()
            assertTrue(repository.groupLinksSaved.isEmpty())
            assertNull(vm.uiState.value.groupLink.editor)

            vm.openGroupLink()
            vm.onGroupLinkInput("https://chat.whatsapp.com/ZyXwVuTsRqPoNmLkJiHgFe")
            vm.saveGroupLink()
            runCurrent()
            assertEquals(listOf("https://chat.whatsapp.com/ZyXwVuTsRqPoNmLkJiHgFe"), repository.groupLinksSaved)
            assertEquals(ManifestNotice.GroupLinkSaved(replaced = true), vm.uiState.value.notice)
        }

    @Test
    fun `a refused save keeps the sheet open with the reason`() =
        runViewModelTest {
            val cases =
                listOf(
                    apiError(ApiErrorCodes.VALIDATION_FAILED, 400) to GroupLinkProblem.Invalid,
                    apiError(ApiErrorCodes.DEPARTURE_NOT_OPEN, 409) to GroupLinkProblem.NotOpen,
                    apiError(ApiErrorCodes.RATE_LIMITED, 429, retryAfter = 120) to GroupLinkProblem.TooSoon(START + 120.seconds),
                    AppResult.Failure(AppError.Network) to GroupLinkProblem.Other(AppError.Network),
                )
            cases.forEach { (refusal, expected) ->
                val vm = viewModel(FakeHostWorkspaceRepository(setGroupLink = { _, _ -> refusal }))
                vm.openGroupLink()
                vm.onGroupLinkInput(SAMPLE_GROUP_LINK)
                vm.saveGroupLink()
                runCurrent()
                val editor = assertNotNull(vm.uiState.value.groupLink.editor)
                assertFalse(editor.saving)
                assertEquals(expected, editor.problem)
            }
        }

    @Test
    fun `a closed date takes no new link`() =
        runViewModelTest {
            val vm =
                viewModel(
                    FakeHostWorkspaceRepository(departure = { AppResult.Success(sampleDeparture(status = HostDepartureStatus.CANCELLED)) }),
                )
            vm.openGroupLink()
            assertNull(vm.uiState.value.groupLink.editor)
        }

    // ---------- remove ----------

    @Test
    fun `remove asks first - then removes on a closed date too and reads the manifest again`() =
        runViewModelTest {
            val repository = withLink(status = HostDepartureStatus.COMPLETED)
            val vm = viewModel(repository)
            vm.openRemoveGroupLink()
            assertNotNull(vm.uiState.value.groupLink.removal)
            assertEquals(0, repository.groupLinkRemovals)
            val reads = repository.departureReads.size
            vm.confirmRemoveGroupLink()
            runCurrent()
            assertEquals(1, repository.groupLinkRemovals)
            assertNull(vm.uiState.value.groupLink.removal)
            assertEquals(ManifestNotice.GroupLinkRemoved, vm.uiState.value.notice)
            assertEquals(reads + 1, repository.departureReads.size)
        }

    @Test
    fun `a refused removal stays in its sheet`() =
        runViewModelTest {
            val repository = withLink()
            repository.removeGroupLink = { apiError(ApiErrorCodes.RATE_LIMITED, 429) }
            val vm = viewModel(repository)
            vm.openRemoveGroupLink()
            vm.confirmRemoveGroupLink()
            runCurrent()
            assertEquals(GroupLinkRemoval(problem = GroupLinkProblem.TooSoon(null)), vm.uiState.value.groupLink.removal)
        }

    // ---------- send ----------

    @Test
    fun `send uses a new key per press and says the server's counts`() =
        runViewModelTest {
            val repository = withLink()
            val vm = viewModel(repository)
            val reads = repository.departureReads.size
            vm.sendGroupLink()
            runCurrent()
            vm.sendGroupLink()
            runCurrent()
            assertEquals(listOf("key-1", "key-2"), repository.groupLinkSends)
            assertEquals(ManifestNotice.GroupLinkSent(sentTo = 3, alreadySent = 1, unreachable = 0), vm.uiState.value.notice)
            assertFalse(vm.uiState.value.groupLink.sending)
            assertEquals(reads + 2, repository.departureReads.size)
        }

    @Test
    fun `after no answer Try again sends the same key - and the next press after a clear answer a new one`() =
        runViewModelTest {
            val repository = withLink()
            repository.sendGroupLink = { _, _ -> AppResult.Failure(AppError.Timeout) }
            val vm = viewModel(repository)
            vm.sendGroupLink()
            runCurrent()
            assertEquals(GroupLinkProblem.NoAnswer, vm.uiState.value.groupLink.sendProblem)

            vm.sendGroupLink()
            runCurrent()
            assertEquals(listOf("key-1", "key-1"), repository.groupLinkSends)

            repository.sendGroupLink = { _, _ -> apiError(ApiErrorCodes.RATE_LIMITED, 429, retryAfter = 60) }
            vm.sendGroupLink()
            runCurrent()
            assertEquals(GroupLinkProblem.TooSoon(START + 60.seconds), vm.uiState.value.groupLink.sendProblem)
            vm.sendGroupLink()
            runCurrent()
            assertEquals(listOf("key-1", "key-1", "key-1", "key-2"), repository.groupLinkSends)
        }

    @Test
    fun `a new link after a send with no answer is sent with a new key`() =
        runViewModelTest {
            val repository = withLink()
            repository.sendGroupLink = { _, _ -> AppResult.Failure(AppError.Timeout) }
            val vm = viewModel(repository)
            vm.sendGroupLink()
            runCurrent()
            assertEquals(GroupLinkProblem.NoAnswer, vm.uiState.value.groupLink.sendProblem)

            vm.openGroupLink()
            vm.onGroupLinkInput("https://chat.whatsapp.com/ZyXwVuTsRqPoNmLkJiHgFe")
            vm.saveGroupLink()
            runCurrent()
            assertNull(vm.uiState.value.groupLink.sendProblem)

            vm.sendGroupLink()
            runCurrent()
            assertEquals(listOf("key-1", "key-2"), repository.groupLinkSends)
        }

    @Test
    fun `dismissing a no-answer problem ends that press`() =
        runViewModelTest {
            val repository = withLink()
            repository.sendGroupLink = { _, _ -> AppResult.Failure(AppError.Network) }
            val vm = viewModel(repository)
            vm.sendGroupLink()
            runCurrent()
            vm.dismissGroupLinkProblem()
            assertNull(vm.uiState.value.groupLink.sendProblem)
            vm.sendGroupLink()
            runCurrent()
            assertEquals(listOf("key-1", "key-2"), repository.groupLinkSends)
        }

    @Test
    fun `send problems come from the code and reason`() =
        runViewModelTest {
            val cases =
                listOf(
                    apiError(ApiErrorCodes.CONFLICT, 409, ApiErrorReasons.NO_GROUP_LINK) to GroupLinkProblem.NoLink,
                    apiError(ApiErrorCodes.DEPARTURE_NOT_OPEN, 409) to GroupLinkProblem.NotOpen,
                    apiError(ApiErrorCodes.INTERNAL_ERROR, 500) to GroupLinkProblem.NoAnswer,
                )
            cases.forEach { (refusal, expected) ->
                val repository = withLink()
                repository.sendGroupLink = { _, _ -> refusal }
                val vm = viewModel(repository)
                vm.sendGroupLink()
                runCurrent()
                assertEquals(expected, vm.uiState.value.groupLink.sendProblem)
            }
            val reused = apiError(ApiErrorCodes.CONFLICT, 409, ApiErrorReasons.IDEMPOTENCY_KEY_REUSED)
            val repository = withLink()
            repository.sendGroupLink = { _, _ -> reused }
            val vm = viewModel(repository)
            vm.sendGroupLink()
            runCurrent()
            assertEquals(GroupLinkProblem.Other(reused.error), vm.uiState.value.groupLink.sendProblem)
            // A reused key is a clear answer: the next press takes a new key.
            vm.sendGroupLink()
            runCurrent()
            assertEquals(listOf("key-1", "key-2"), repository.groupLinkSends)
        }

    @Test
    fun `nothing is sent without a link or on a closed date`() =
        runViewModelTest {
            val none = FakeHostWorkspaceRepository()
            viewModel(none).sendGroupLink()
            val closed = withLink(status = HostDepartureStatus.CANCELLED)
            viewModel(closed).sendGroupLink()
            runCurrent()
            assertTrue(none.groupLinkSends.isEmpty())
            assertTrue(closed.groupLinkSends.isEmpty())
        }

    private companion object {
        val START: Instant = Instant.parse("2026-11-20T16:00:00Z")
    }
}
