package eg.seero.feature.guide.data

import eg.seero.core.boarding.BoardingScan
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.network.auth.SessionState
import eg.seero.feature.guide.model.GuideAssignmentDto
import eg.seero.feature.guide.model.GuideBoardRequest
import eg.seero.feature.guide.model.GuideBoardingDto
import eg.seero.feature.guide.model.GuideDepartureDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Guide mode's routes (MG-B2 assignments, MG-B3 the date and its scans), on the traveller's own sign-in: a guide is an app
 * account with the `GUIDE` role, not a second session as host mode has. Nothing is kept here, so nothing can outlive a
 * sign-out; the view models leave their screens when [signedOut] says so.
 */
internal interface GuideWorkRepository {
    /** True once nobody is signed in: every guide-mode screen leaves (the manifest holds travellers' phones). */
    val signedOut: Flow<Boolean>

    /** Which sign-in an answer belongs to: a view model drops an answer whose sign-in changed while it was out. */
    val currentSignIn: Long

    suspend fun assignments(): AppResult<List<GuideAssignmentDto>>

    suspend fun accept(assignmentId: String): AppResult<GuideAssignmentDto>

    suspend fun decline(assignmentId: String): AppResult<GuideAssignmentDto>

    suspend fun withdraw(assignmentId: String): AppResult<GuideAssignmentDto>

    suspend fun departure(departureId: String): AppResult<GuideDepartureDto>

    suspend fun board(
        departureId: String,
        idempotencyKey: String,
        scan: BoardingScan,
    ): AppResult<GuideBoardingDto>

    suspend fun undoBoarding(
        departureId: String,
        ref: String,
    ): AppResult<Unit>
}

internal class DefaultGuideWorkRepository(
    private val api: GuideApiService,
    private val session: AuthSession,
) : GuideWorkRepository {
    override val signedOut: Flow<Boolean> = session.state.map { it is SessionState.SignedOut }

    override val currentSignIn: Long get() = session.currentSignIn

    override suspend fun assignments() = withGuideRole { api.assignments() }

    override suspend fun accept(assignmentId: String) = withGuideRole { api.accept(assignmentId) }

    override suspend fun decline(assignmentId: String) = withGuideRole { api.decline(assignmentId) }

    override suspend fun withdraw(assignmentId: String) = withGuideRole { api.withdraw(assignmentId) }

    override suspend fun departure(departureId: String) = withGuideRole { api.departure(departureId) }

    override suspend fun board(
        departureId: String,
        idempotencyKey: String,
        scan: BoardingScan,
    ): AppResult<GuideBoardingDto> =
        withGuideRole {
            api.board(
                departureId,
                idempotencyKey,
                when (scan) {
                    is BoardingScan.Code -> GuideBoardRequest(qrPayload = scan.payload)
                    is BoardingScan.Typed -> GuideBoardRequest(ref = scan.ref)
                },
            )
        }

    override suspend fun undoBoarding(
        departureId: String,
        ref: String,
    ) = withGuideRole { api.undoBoarding(departureId, ref) }

    /**
     * A FORBIDDEN with no reason is a token without the `GUIDE` role: one made before the profile existed (created on
     * another phone, or the refresh after `createMyGuideProfile` could not be sent). Refresh the sign-in once and send
     * again; the same key goes with a scan, so a retried scan is still one scan. A second refusal is the answer.
     */
    private suspend fun <T> withGuideRole(call: suspend () -> AppResult<T>): AppResult<T> {
        val first = call()
        val error = (first as? AppResult.Failure)?.error
        if (!error.lacksGuideRole() || !session.refreshNow()) return first
        return call()
    }
}

/** FORBIDDEN without a reason: the token has no `GUIDE` role (a suspension or a date not assigned always names one). */
internal fun AppError?.lacksGuideRole(): Boolean = this is AppError.Api && code == ApiErrorCodes.FORBIDDEN && reason == null

/** What a refused guide-mode request means for the screen. */
internal enum class GuideRefusal {
    /** FORBIDDEN `GUIDE_SUSPENDED`: every guide route refuses until staff lift it. */
    Suspended,

    /** FORBIDDEN `GUIDE_NOT_ASSIGNED`, or NOT_FOUND: not (any more) one of the guide's accepted dates. */
    NotAssigned,

    /** Anything else: the error's own words, and a way to try again. */
    Other,
}

internal fun AppError.guideRefusal(): GuideRefusal =
    when {
        this !is AppError.Api -> GuideRefusal.Other
        code == ApiErrorCodes.FORBIDDEN && reason == ApiErrorReasons.GUIDE_SUSPENDED -> GuideRefusal.Suspended
        code == ApiErrorCodes.FORBIDDEN && reason == ApiErrorReasons.GUIDE_NOT_ASSIGNED -> GuideRefusal.NotAssigned
        code == ApiErrorCodes.NOT_FOUND -> GuideRefusal.NotAssigned
        else -> GuideRefusal.Other
    }
