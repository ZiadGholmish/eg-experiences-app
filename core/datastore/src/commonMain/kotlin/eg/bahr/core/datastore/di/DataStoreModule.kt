package eg.bahr.core.datastore.di

import eg.bahr.core.common.auth.DeviceIdRenewal
import eg.bahr.core.common.auth.DeviceIdSource
import eg.bahr.core.common.auth.HostSessionStore
import eg.bahr.core.common.auth.InstallSecretStore
import eg.bahr.core.common.auth.SessionStore
import eg.bahr.core.datastore.ActiveHoldStore
import eg.bahr.core.datastore.AppSettingsStore
import eg.bahr.core.datastore.LegacyTicketCodes
import eg.bahr.core.datastore.PreferencesActiveHoldStore
import eg.bahr.core.datastore.PreferencesDeviceIdStore
import eg.bahr.core.datastore.PreferencesPushPromptStore
import eg.bahr.core.datastore.PreferencesRecentSearchesStore
import eg.bahr.core.datastore.PreferencesUpdateOfferStore
import eg.bahr.core.datastore.PreferencesWaitlistJoinsStore
import eg.bahr.core.datastore.PushPromptStore
import eg.bahr.core.datastore.RecentSearchesStore
import eg.bahr.core.datastore.UpdateOfferStore
import eg.bahr.core.datastore.WaitlistJoinsStore
import eg.bahr.core.datastore.secureHostSessionStore
import eg.bahr.core.datastore.secureInstallSecretStore
import eg.bahr.core.datastore.secureSessionStore
import org.koin.dsl.binds
import org.koin.dsl.module

/**
 * The `DataStore<Preferences>` itself is bound by the app module, which is the
 * only place that can produce a platform file path.
 */
val dataStoreModule =
    module {
        single { AppSettingsStore(get()) }
        single<ActiveHoldStore> { PreferencesActiveHoldStore(get()) }
        single<RecentSearchesStore> { PreferencesRecentSearchesStore(get()) }
        single<WaitlistJoinsStore> { PreferencesWaitlistJoinsStore(get()) }
        // M5-M4 kept the boarding codes here; since MO-M2 they live in core:database, and this drops what an older version left.
        single { LegacyTicketCodes(get()) }
        // The sign-in (M3-M0): secure storage per platform; and the per-install `X-Device-Id`.
        single<SessionStore> { secureSessionStore(get()) }
        // Host mode's sign-in (M5-M1): an item of its own in the same secure storage, never the traveller's.
        single<HostSessionStore> { secureHostSessionStore(get()) }
        // One store behind both: the id that is renewed is the id that is sent (M3-M5).
        single { PreferencesDeviceIdStore(get()) } binds arrayOf(DeviceIdSource::class, DeviceIdRenewal::class)
        // The install secret `registerDevice` issues (M3-M5), in secure storage like the session.
        single<InstallSecretStore> { secureInstallSecretStore(get()) }
        // The push pre-prompt's "Not now" count (M3-M5).
        single<PushPromptStore> { PreferencesPushPromptStore(get()) }
        // The offered update's banner, answered once per version (MU-M1).
        single<UpdateOfferStore> { PreferencesUpdateOfferStore(get()) }
    }
