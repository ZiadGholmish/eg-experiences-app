package eg.seero.feature.auth.data

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.auth.SessionState
import eg.seero.feature.auth.model.AccountDto
import eg.seero.feature.auth.model.AuthProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Records what the view models asked for; each answer is a settable lambda. */
internal class FakeAuthRepository(
    initial: SessionState = SessionState.SignedOut,
    var signIn: suspend (AuthProvider, String, String, String?) -> AppResult<AccountDto> = { _, _, _, _ -> AppResult.Success(account()) },
    var updateProfile: suspend (String?, String?) -> AppResult<AccountDto> = { name, phone ->
        AppResult.Success(account(name = name, phone = phone, profileComplete = true))
    },
    var deleteAccount: suspend (String?) -> AppResult<Unit> = { AppResult.Success(Unit) },
    /** `getMe`; no answer by default (the session's view stands in). */
    var currentAccount: suspend () -> AppResult<AccountDto> = {
        AppResult.Failure(AppError.Network)
    },
) : AuthRepository {
    val state = MutableStateFlow(initial)
    override val session: StateFlow<SessionState> = state

    /** As the real repository: a sign-in without a complete profile asks for it. */
    val prompt = MutableStateFlow<ProfilePrompt?>(null)
    override val profilePrompt: StateFlow<ProfilePrompt?> = prompt

    val draft = MutableStateFlow<ProfileDraft?>(null)
    override val profileDraft: StateFlow<ProfileDraft?> = draft

    override fun setProfileDraft(draft: ProfileDraft) {
        if (prompt.value != null) this.draft.value = draft
    }

    override fun askForProfile(prompt: ProfilePrompt) {
        draft.value = null
        this.prompt.value = prompt
    }

    override fun closeProfilePrompt() {
        draft.value = null
        prompt.value = null
    }

    val signIns = mutableListOf<SignInCall>()
    val profiles = mutableListOf<Pair<String?, String?>>()
    val deletions = mutableListOf<String?>()

    data class SignInCall(
        val provider: AuthProvider,
        val idToken: String,
        val rawNonce: String,
        val appleName: String?,
        val hint: ContactHint? = null,
    )

    override suspend fun signIn(
        provider: AuthProvider,
        idToken: String,
        rawNonce: String,
        appleName: String?,
        hint: ContactHint?,
    ): AppResult<AccountDto> {
        signIns += SignInCall(provider, idToken, rawNonce, appleName, hint)
        return signIn.invoke(provider, idToken, rawNonce, appleName).also { result ->
            val account = (result as? AppResult.Success)?.data ?: return@also
            if (!account.profileComplete) askForProfile(account.profilePrompt(hint))
        }
    }

    /**
     * As the real repository, on a scope of its own rather than the caller's (GAP-M1 R2-1). On the test's Main
     * dispatcher, so `advanceUntilIdle` runs it.
     */
    override fun askForMissingProfile(hint: ContactHint?) {
        CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
            missingProfilePrompt(session, hint, currentAccount)?.let(::askForProfile)
        }
    }

    override suspend fun updateProfile(
        name: String?,
        phone: String?,
    ): AppResult<AccountDto> {
        profiles += name to phone
        return updateProfile.invoke(name, phone)
    }

    override suspend fun deleteAccount(appleAuthorizationCode: String?): AppResult<Unit> {
        deletions += appleAuthorizationCode
        return deleteAccount.invoke(appleAuthorizationCode)
    }

    companion object {
        fun account(
            name: String? = null,
            phone: String? = null,
            profileComplete: Boolean = false,
            providers: List<String> = listOf("google"),
        ) = AccountDto(
            id = "8a5d2c1e-0b7f-4e3a-9c6d-1f2e3a4b5c6d",
            name = name,
            phone = phone,
            locale = "ar",
            providers = providers,
            profileComplete = profileComplete,
        )
    }
}
