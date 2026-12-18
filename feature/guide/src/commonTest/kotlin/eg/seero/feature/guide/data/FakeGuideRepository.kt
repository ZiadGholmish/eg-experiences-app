package eg.seero.feature.guide.data

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.feature.guide.model.CreateGuideProfileRequest
import eg.seero.feature.guide.model.GuideProfileDto
import eg.seero.feature.guide.model.UpdateGuideProfileRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.LocalDate

/** A hand-written [GuideRepository]: each call answers what its lambda says and is recorded. */
internal class FakeGuideRepository(
    profile: GuideProfileDto? = null,
    override val accountName: String? = "Menna Hassan",
) : GuideRepository {
    val profileState = MutableStateFlow(profile)
    override val profile = profileState
    override val current: GuideProfileDto? get() = profileState.value

    /** True unless a test plays a recreated process, where nothing was read yet. */
    override var known: Boolean = true

    var loadAnswer: () -> AppResult<GuideProfileDto?> = { AppResult.Success(profileState.value) }
    var answer: (String) -> AppResult<GuideProfileDto> = { AppResult.Success(profileState.value ?: profile()) }

    val created = mutableListOf<CreateGuideProfileRequest>()
    val updated = mutableListOf<UpdateGuideProfileRequest>()
    val daysSent = mutableListOf<List<LocalDate>>()
    val calls = mutableListOf<String>()
    var loads = 0

    /** `getMe`'s phone (GAP-M2); null by default, as an account with none or an answer that failed. */
    var accountPhoneAnswer: suspend () -> String? = { null }

    override suspend fun accountPhone(): String? = accountPhoneAnswer()

    override suspend fun load(): AppResult<GuideProfileDto?> {
        loads++
        return loadAnswer().also {
            if (it is AppResult.Success) {
                profileState.value = it.data
                known = true
            }
        }
    }

    override suspend fun create(request: CreateGuideProfileRequest) = record("create").also { created += request }

    override suspend fun update(request: UpdateGuideProfileRequest) = record("update").also { updated += request }

    override suspend fun setPhoto(jpeg: ByteArray) = record("photo")

    override suspend fun removePhoto() = record("removePhoto")

    override suspend fun setUnavailableDays(days: List<LocalDate>) = record("days").also { daysSent += days }

    override suspend fun rotateInviteCode() = record("rotate")

    private fun record(call: String): AppResult<GuideProfileDto> {
        calls += call
        return answer(call).also { if (it is AppResult.Success) profileState.value = it.data }
    }

    private val noticeState = MutableStateFlow<GuideNotice?>(null)
    override val notice: StateFlow<GuideNotice?> = noticeState
    val notices = mutableListOf<GuideNotice>()

    override fun setNotice(notice: GuideNotice?) {
        notice?.let { notices += it }
        noticeState.value = notice
    }

    var clears = 0

    override fun clear() {
        clears++
        profileState.value = null
        noticeState.value = null
        known = false
    }

    companion object {
        fun profile(
            name: String = "Menna Hassan",
            bio: String? = "Guiding since 2018.",
            days: List<LocalDate> = emptyList(),
            code: String = "K7Q2MX",
        ) = GuideProfileDto(
            id = "5f0c7a52-3c1e-4c55-9d0b-2f3c8e1a7b44",
            name = name,
            phone = "01012345678",
            city = "Alexandria",
            languages = listOf("ar", "en"),
            bio = bio,
            inviteCode = code,
            unavailableDays = days,
            createdAt = "2026-12-08T10:00:00Z",
        )

        fun api(
            code: String,
            status: Int,
            reason: String? = null,
        ) = AppResult.Failure(AppError.Api(code, null, status, reason))
    }
}
