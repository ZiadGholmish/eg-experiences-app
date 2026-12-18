package eg.seero.feature.notifications.presentation

import androidx.lifecycle.ViewModelStore
import androidx.paging.testing.asSnapshot
import eg.seero.core.common.error.AppErrorController
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.auth.SessionState
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.notifications.data.AlertsCenter
import eg.seero.feature.notifications.data.FakeNotificationsRepository
import eg.seero.feature.notifications.data.InboxOwner
import eg.seero.feature.notifications.data.NotificationFixtures
import eg.seero.feature.notifications.data.NotificationFixtures.item
import eg.seero.feature.notifications.data.appScope
import eg.seero.feature.notifications.model.NotificationDto
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The notifications page (M3-M6): the inbox of whoever is signed in (or the install's, signed out), Today / Earlier in
 * Cairo, and every change shown at once with the bell's count following it, settled by the server's answer.
 */
class NotificationsViewModelTest {
    private val signedIn = SessionState.SignedIn("Sara", profileComplete = true, providers = setOf("google"))
    private val clock =
        object : Clock {
            override fun now() = Instant.parse(NotificationFixtures.NOW)
        }

    /** Newest first: two from today (one read), one from yesterday in Cairo (21:30 UTC is 00:30 the next day there). */
    private val mixed =
        listOf(
            NotificationFixtures.seatOpened(id = "n1", createdAt = "2026-10-24T08:48:00Z"),
            item(id = "n2", createdAt = "2026-10-23T21:30:00Z", readAt = "2026-10-24T08:00:00Z"),
            item(id = "n3", type = "review_rejected", createdAt = "2026-10-23T20:59:00Z"),
        )

    private class Page(
        val vm: NotificationsViewModel,
        val repository: FakeNotificationsRepository,
        val center: AlertsCenter,
        val errors: AppErrorController,
        val store: ViewModelStore,
    )

    private fun TestScope.page(
        session: SessionState = signedIn,
        inbox: List<NotificationDto> = mixed,
        owner: InboxOwner = if (session is SessionState.SignedIn) InboxOwner.Account else InboxOwner.Guest,
    ): Page {
        val repository = FakeNotificationsRepository(loaded = session, inboxes = mapOf(owner to inbox))
        val center = AlertsCenter(repository, registrations = emptyFlow(), scope = appScope())
        val errors = AppErrorController()
        val vm = NotificationsViewModel(repository, center, errors, clock)
        // A store of its own, so a test can close the page (onCleared) as navigation would.
        val store = ViewModelStore().also { it.put("page", vm) }
        return Page(vm, repository, center, errors, store)
    }

    private suspend fun NotificationsViewModel.items() = notifications.asSnapshot().filterIsInstance<InboxEntry.Item>()

    private suspend fun NotificationsViewModel.entries() = notifications.asSnapshot().map { it.key }

    @Test
    fun `signed in - the account's inbox newest first - grouped Today then Earlier in Cairo`() =
        runViewModelTest {
            val (vm, repository) = page().let { it.vm to it.repository }
            advanceUntilIdle()

            assertEquals(listOf("header-Today", "n1", "n2", "header-Earlier", "n3"), vm.entries())
            val (seat, booking, review) = vm.items()
            assertEquals(AlertKind.SeatOpened, seat.kind)
            assertEquals(AlertTarget.Trip("burullus-dawn", date = "2026-10-31", placeOpened = true), seat.target)
            assertEquals(AlertTarget.Booking("BRL-7K4M2X9P"), booking.target)
            assertEquals(listOf(false, true, false), listOf(seat.read, booking.read, review.read))
            assertEquals(AlertKind.ReviewRejected, review.kind)
            assertTrue(repository.pageReads > 0)
        }

    @Test
    fun `signed out - it is this install's guest inbox - no sign-in prompt`() =
        runViewModelTest {
            val page = page(session = SessionState.SignedOut, inbox = listOf(item("g1", type = "broadcast")))
            advanceUntilIdle()

            assertEquals(listOf("g1"), page.vm.items().map { it.id })
            assertEquals(1, page.center.count.value)
        }

    @Test
    fun `a tap on an unread item reads it - the bell follows - a read one sends nothing`() =
        runViewModelTest {
            val page = page()
            advanceUntilIdle()
            assertEquals(2, page.center.count.value)
            val (seat, booking) = page.vm.items()

            page.vm.open(seat)
            assertEquals(1, page.center.count.value, "at once, before the server answers")
            advanceUntilIdle()
            page.vm.open(booking)
            advanceUntilIdle()

            assertEquals(listOf("mark(Account:n1:true)"), page.repository.calls)
            assertTrue(
                page.vm
                    .items()
                    .first()
                    .read,
            )
            assertEquals(1, page.center.count.value, "the server's count, read again")
        }

    @Test
    fun `mark as unread from the menu - and a failure puts it back and says so`() =
        runViewModelTest {
            val page = page()
            advanceUntilIdle()
            val booking = page.vm.items()[1]

            page.vm.setRead(booking, read = false)
            advanceUntilIdle()
            assertEquals(listOf("mark(Account:n2:false)"), page.repository.calls)
            assertEquals(false, page.vm.items()[1].read)
            assertEquals(3, page.center.count.value)

            page.repository.fail = mapOf("mark" to AppResult.Failure(AppError.Network))
            page.vm.setRead(page.vm.items()[2], read = true)
            advanceUntilIdle()
            assertEquals(false, page.vm.items()[2].read, "the change is undone")
            assertEquals(
                AppError.Network,
                page.errors.current
                    .first()
                    ?.error,
            )
            assertEquals(3, page.center.count.value)
        }

    @Test
    fun `asking to delete opens the sheet - nothing is hidden or sent - Cancel leaves the row as it was`() =
        runViewModelTest {
            val page = page()
            advanceUntilIdle()
            val seat = page.vm.items().first()

            page.vm.askDelete(seat)
            assertEquals(seat, page.vm.uiState.value.confirmDelete)
            assertEquals(listOf("n1", "n2", "n3"), page.vm.items().map { it.id }, "asking hides nothing")

            page.vm.dismissDelete()
            advanceUntilIdle()
            assertNull(page.vm.uiState.value.confirmDelete)
            assertEquals(listOf("n1", "n2", "n3"), page.vm.items().map { it.id })
            assertEquals(2, page.center.count.value)
            assertTrue(page.repository.calls.isEmpty(), "Cancel sends nothing")
        }

    @Test
    fun `Delete in the sheet - the row goes at once and one DELETE is sent - the bell follows`() =
        runViewModelTest {
            val page = page()
            advanceUntilIdle()
            val seat = page.vm.items().first()

            page.vm.askDelete(seat)
            page.vm.delete()
            assertNull(page.vm.uiState.value.confirmDelete)
            assertEquals(listOf("n2", "n3"), page.vm.items().map { it.id }, "at once, before the server answers")
            assertEquals(1, page.center.count.value)
            advanceUntilIdle()

            assertEquals(listOf("delete(Account:n1)"), page.repository.calls)
            assertEquals(listOf("n2", "n3"), page.vm.items().map { it.id })
            assertEquals(1, page.center.count.value)

            page.vm.delete()
            advanceUntilIdle()
            assertEquals(listOf("delete(Account:n1)"), page.repository.calls, "a second Delete with no sheet up sends nothing")
        }

    @Test
    fun `a confirmed delete still goes when the page closes at once`() =
        runViewModelTest {
            val page = page()
            advanceUntilIdle()

            page.vm.askDelete(page.vm.items()[1])
            page.vm.delete()
            page.store.clear()
            advanceUntilIdle()

            assertEquals(listOf("delete(Account:n2)"), page.repository.calls)
        }

    @Test
    fun `a delete that fails brings the item back and says so`() =
        runViewModelTest {
            val page = page()
            advanceUntilIdle()
            page.repository.fail = mapOf("delete" to AppResult.Failure(AppError.Network))

            page.vm.askDelete(page.vm.items().first())
            page.vm.delete()
            advanceUntilIdle()

            assertEquals(listOf("n1", "n2", "n3"), page.vm.items().map { it.id })
            assertEquals(
                AppError.Network,
                page.errors.current
                    .first()
                    ?.error,
            )
        }

    /** Already gone on the server (deleted on another phone): NOT_FOUND is what was asked for, not a failure (M3-M23). */
    @Test
    fun `a delete answered NOT_FOUND counts as done - the row stays gone - no error - the bell does not come back`() =
        runViewModelTest {
            val page = page()
            advanceUntilIdle()
            val seat = page.vm.items().first()
            // Deleted on another phone meanwhile: the server no longer has it.
            page.repository.inboxes[InboxOwner.Account]?.removeAll { it.id == seat.id }
            page.repository.fail =
                mapOf("delete" to AppResult.Failure(AppError.Api(ApiErrorCodes.NOT_FOUND, message = null, httpStatus = HTTP_NOT_FOUND)))

            page.vm.askDelete(seat)
            page.vm.delete()
            advanceUntilIdle()

            assertEquals(listOf("n2", "n3"), page.vm.items().map { it.id })
            assertNull(page.errors.current.first())
            assertEquals(listOf("delete(Account:n1)"), page.repository.calls)
            assertEquals(1, page.center.count.value)
        }

    @Test
    fun `a sign-out while the sheet is up closes it - nothing is deleted in either inbox`() =
        runViewModelTest {
            val page = page()
            advanceUntilIdle()
            page.vm.askDelete(page.vm.items().first())

            page.repository.state.value = SessionState.SignedOut
            advanceUntilIdle()
            page.vm.delete()
            advanceUntilIdle()

            assertNull(page.vm.uiState.value.confirmDelete)
            assertTrue(page.repository.calls.none { it.startsWith("delete") })
        }

    @Test
    fun `mark all as read - every row reads read and the bell clears - a failure puts it back`() =
        runViewModelTest {
            val page = page()
            advanceUntilIdle()

            page.vm.markAllRead()
            assertEquals(0, page.center.count.value)
            assertTrue(page.vm.items().all { it.read })
            advanceUntilIdle()
            assertEquals(listOf("markAllRead(Account)"), page.repository.calls)

            val failing = page(inbox = mixed)
            advanceUntilIdle()
            failing.repository.fail = mapOf("markAllRead" to AppResult.Failure(AppError.Network))
            failing.vm.markAllRead()
            advanceUntilIdle()
            assertEquals(listOf(false, true, false), failing.vm.items().map { it.read })
            assertEquals(2, failing.center.count.value)
            assertNotNull(failing.errors.current.first())
        }

    @Test
    fun `an item marked unread after mark all as read stays unread`() =
        runViewModelTest {
            val page = page()
            advanceUntilIdle()
            page.vm.markAllRead()
            advanceUntilIdle()

            page.vm.setRead(page.vm.items().first(), read = false)
            advanceUntilIdle()

            assertEquals(listOf(false, true, true), page.vm.items().map { it.read })
        }

    @Test
    fun `clear read asks first - then deletes the read items and reads the list again`() =
        runViewModelTest {
            val page = page()
            advanceUntilIdle()
            page.vm.items()

            page.vm.askClearRead()
            assertTrue(page.vm.uiState.value.confirmClearRead)
            page.vm.clearRead()
            advanceUntilIdle()

            assertEquals(listOf("clearRead(Account)"), page.repository.calls)
            assertEquals(false, page.vm.uiState.value.confirmClearRead)
            assertEquals(listOf("n1", "n3"), page.vm.items().map { it.id })
        }

    @Test
    fun `a push while the page is open reads the list again`() =
        runViewModelTest {
            val page = page()
            advanceUntilIdle()
            page.vm.items()
            val before = page.repository.pageReads

            page.repository.inboxes[InboxOwner.Account]?.add(0, item("n0", type = "host_message", createdAt = "2026-10-24T08:59:30Z"))
            page.center.onPushReceived()
            advanceUntilIdle()

            assertEquals(
                "n0",
                page.vm
                    .items()
                    .first()
                    .id,
            )
            assertTrue(page.repository.pageReads > before)
            assertEquals(3, page.center.count.value)
        }

    @Test
    fun `signing out swaps the account's inbox for the install's - nothing of the account stays`() =
        runViewModelTest {
            val repository =
                FakeNotificationsRepository(
                    loaded = signedIn,
                    inboxes = mapOf(InboxOwner.Account to mixed, InboxOwner.Guest to listOf(item("g1", type = "broadcast"))),
                )
            val center = AlertsCenter(repository, registrations = emptyFlow(), scope = appScope())
            val vm = NotificationsViewModel(repository, center, AppErrorController(), clock)
            advanceUntilIdle()
            assertEquals(listOf("n1", "n2", "n3"), vm.items().map { it.id })

            repository.state.value = SessionState.SignedOut
            advanceUntilIdle()

            assertEquals(listOf("g1"), vm.items().map { it.id })
            assertEquals(1, center.count.value)
            assertIs<SessionState.SignedOut>(vm.uiState.value.session)
        }

    private companion object {
        const val HTTP_NOT_FOUND = 404
    }
}
