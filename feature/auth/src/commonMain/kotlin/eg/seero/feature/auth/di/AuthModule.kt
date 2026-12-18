package eg.seero.feature.auth.di

import eg.seero.feature.auth.data.AuthApiService
import eg.seero.feature.auth.data.AuthRepository
import eg.seero.feature.auth.data.DefaultAuthRepository
import eg.seero.feature.auth.presentation.CompleteProfileViewModel
import eg.seero.feature.auth.presentation.DeleteAccountViewModel
import eg.seero.feature.auth.presentation.SignInViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * Sign-in and the account (M3-M0). `AuthSession` and `DeviceIdSource` come from the core modules;
 * [AuthConfig] (and on iOS the Swift `NativeSignIn`) from the app module.
 */
val authModule =
    module {
        single { AuthApiService(get()) }
        single<AuthRepository> { DefaultAuthRepository(get(), get()) }
        // The sign-in sheet passes checkout's ContactHint (GAP-M1); the Profile/Alerts buttons pass nothing.
        viewModel { params -> SignInViewModel(get(), hint = params.getOrNull()) }
        viewModel { DeleteAccountViewModel(get()) }
        viewModel { CompleteProfileViewModel(get()) }
    }
