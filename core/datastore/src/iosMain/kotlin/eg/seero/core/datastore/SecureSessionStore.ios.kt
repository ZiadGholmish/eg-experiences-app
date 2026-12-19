package eg.seero.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import eg.seero.core.common.auth.HostSessionStore
import eg.seero.core.common.auth.InstallSecretStore
import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.auth.StoredSession
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDefaults
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

/** iOS keeps the session in the Keychain; the preferences file is not used. */
actual fun secureSessionStore(dataStore: DataStore<Preferences>): SessionStore = KeychainSessionStore()

/**
 * Host mode's sign-in (M5-M1): a Keychain item of its own (its own service and its own "owned" flag), so the first-read
 * wipe of a new install and every write stay apart from the traveller's item.
 */
actual fun secureHostSessionStore(dataStore: DataStore<Preferences>): HostSessionStore =
    KeychainHostSessionStore(KeychainSessionStore(service = HOST_SERVICE, ownedKey = HOST_OWNED_KEY))

private class KeychainHostSessionStore(
    store: SessionStore,
) : HostSessionStore,
    SessionStore by store

private const val HOST_SERVICE = "eg.seero.hostsession"
private const val HOST_OWNED_KEY = "eg.seero.hostsession.keychainOwned"

/** The install secret (M3-M5): a Keychain item of its own, beside the session's. */
actual fun secureInstallSecretStore(dataStore: DataStore<Preferences>): InstallSecretStore = KeychainInstallSecretStore()

/**
 * One generic-password item ([service], [KeychainItem.ACCOUNT]) holding the session JSON (see [KeychainItem] for the
 * rules: this device only, wiped on the first read of a new install).
 *
 * A failed Keychain call throws with its `OSStatus`; `AuthSession` logs it (and, on a read, starts
 * signed out) instead of the failure passing silently (M3-M0 review #4). [service] is a parameter only
 * so the simulator test can use an item of its own.
 */
internal class KeychainSessionStore(
    service: String = SERVICE,
    defaults: NSUserDefaults = NSUserDefaults.standardUserDefaults,
    ownedKey: String = OWNED_KEY,
) : SessionStore {
    private val item = KeychainItem(service, defaults, ownedKey)

    override suspend fun read(): StoredSession? = SessionCodec.decode(item.read())

    override suspend fun write(session: StoredSession?) = item.write(session?.let(SessionCodec::encode))

    internal companion object {
        const val SERVICE = "eg.seero.session"

        /** In the app's preferences (gone with an uninstall): this install owns the Keychain item. */
        const val OWNED_KEY = "eg.seero.session.keychainOwned"
    }
}

/**
 * The install secret with its device id (M3-M5), in an item of its own. Throws like [KeychainSessionStore]; the
 * registration logs it and carries on without a secret. On an unsigned simulator build the Keychain refuses every
 * call (M3-M0 follow-up), so there the secret is not kept across launches.
 */
internal class KeychainInstallSecretStore(
    service: String = SERVICE,
    defaults: NSUserDefaults = NSUserDefaults.standardUserDefaults,
    ownedKey: String = OWNED_KEY,
) : InstallSecretStore {
    private val item = KeychainItem(service, defaults, ownedKey)

    override suspend fun read(deviceId: String): String? = InstallSecretCodec.secretFor(deviceId, item.read())

    override suspend fun write(
        deviceId: String,
        secret: String?,
    ) = item.write(secret?.let { InstallSecretCodec.encode(deviceId, it) })

    internal companion object {
        const val SERVICE = "eg.seero.install"
        const val OWNED_KEY = "eg.seero.install.keychainOwned"
    }
}

/**
 * One generic-password item ([service], [ACCOUNT]) holding a string, readable after the first unlock and never
 * synced or restored to another device (`…ThisDeviceOnly`): a copied refresh token would be replayed from two
 * devices, which revokes the sign-in (openapi `refreshTokens`), and a copied install secret would let two phones
 * act as one install.
 *
 * The Keychain outlives an uninstall, the preferences do not. So the first read of an install (no
 * [ownedKey] in [defaults] yet) deletes whatever item a previous install left, and an install that
 * starts signed out stays signed out, as on Android (M3-M0 review #7).
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private class KeychainItem(
    private val service: String,
    private val defaults: NSUserDefaults,
    private val ownedKey: String,
) {
    fun read(): String? {
        if (!defaults.boolForKey(ownedKey)) {
            delete()
            defaults.setBool(true, forKey = ownedKey)
            return null
        }
        return memScoped {
            val query =
                query(
                    // CF's own boolean: a Kotlin `true` would cross the bridge as a KotlinBoolean.
                    kSecReturnData to kCFBooleanTrue,
                    kSecMatchLimit to kSecMatchLimitOne,
                )
            val result = alloc<CFTypeRefVar>()
            val status = SecItemCopyMatching(query, result.ptr)
            CFRelease(query)
            when (status) {
                errSecSuccess -> Unit
                errSecItemNotFound -> return@memScoped null
                else -> error("Keychain read failed: OSStatus $status")
            }
            val data = CFBridgingRelease(result.value) as? NSData ?: return@memScoped null
            NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
        }
    }

    fun write(value: String?) {
        // Delete then add: simpler than SecItemUpdate's two dictionaries, and a write is rare (sign-in,
        // a token refresh every so often, an install's first registration).
        delete()
        defaults.setBool(true, forKey = ownedKey)
        if (value == null) return
        val data = (value as NSString).dataUsingEncoding(NSUTF8StringEncoding) ?: error("Value not encodable")
        val add =
            query(
                kSecValueData to data,
                kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
            )
        val status = SecItemAdd(add, null)
        CFRelease(add)
        check(status == errSecSuccess) { "Keychain write failed: OSStatus $status" }
    }

    private fun delete() {
        val match = query()
        val status = SecItemDelete(match)
        CFRelease(match)
        check(status == errSecSuccess || status == errSecItemNotFound) { "Keychain delete failed: OSStatus $status" }
    }

    private fun query(vararg extra: Pair<CFStringRef?, Any?>): CFDictionaryRef? = keychainQuery(service, ACCOUNT, *extra)

    companion object {
        const val ACCOUNT = "default"
    }
}

/**
 * A Keychain query for the generic-password item ([service], [account]) plus [extra], as a CFDictionary the caller
 * releases with `CFRelease`.
 *
 * Built with CoreFoundation, not by bridging a Kotlin map: a CF constant that passes through a Kotlin `Any` comes back
 * as a Kotlin object (`kCFBooleanTrue` turns into a `kotlin.Boolean`, then a boxed number, not a CFBoolean), and on a
 * phone the Keychain refuses a read whose `kSecReturnData` is not a CFBoolean with errSecParam (-50): every relaunch
 * read the sign-in as unreadable and started signed out (FIX-SIGNOUT). So CF values ([CPointer]) go in as they are;
 * only a Kotlin [String] or an [NSData] is bridged, once, into a CF object of its own.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun keychainQuery(
    service: String,
    account: String,
    vararg extra: Pair<CFStringRef?, Any?>,
): CFMutableDictionaryRef? {
    val query = CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
    val entries =
        listOf<Pair<CFStringRef?, Any?>>(kSecClass to kSecClassGenericPassword, kSecAttrService to service, kSecAttrAccount to account) +
            extra
    for ((key, value) in entries) {
        when (value) {
            is CPointer<*> -> CFDictionaryAddValue(query, key, value)
            is String, is NSData -> {
                // A +1 CF object of our own; the dictionary retains it, so ours is released at once.
                val bridged = CFBridgingRetain(value)
                CFDictionaryAddValue(query, key, bridged)
                CFRelease(bridged)
            }
            else -> error("Keychain query value of an unexpected type: ${value?.let { it::class }}")
        }
    }
    return query
}
