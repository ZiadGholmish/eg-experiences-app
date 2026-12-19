package eg.seero.core.datastore

import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreFoundation.CFBooleanGetTypeID
import platform.CoreFoundation.CFDictionaryGetValue
import platform.CoreFoundation.CFGetTypeID
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringGetTypeID
import platform.CoreFoundation.kCFBooleanTrue
import platform.Foundation.CFBridgingRelease
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * FIX-SIGNOUT: the query the Keychain is asked with, checked without a Keychain (Gradle's simulator process has none,
 * see [KeychainSessionStoreTest]). On a phone, a read query whose `kSecReturnData` was a Kotlin-boxed `true` instead of
 * CF's boolean was refused with errSecParam (-50), so every relaunch read the stored sign-in as unreadable and started
 * signed out.
 */
@OptIn(ExperimentalForeignApi::class)
class KeychainQueryTest {
    @Test
    fun `a read query carries CF's own boolean and match-limit constants`() {
        val query = keychainQuery("eg.seero.test", "default", kSecReturnData to kCFBooleanTrue, kSecMatchLimit to kSecMatchLimitOne)
        try {
            val returnData = CFDictionaryGetValue(query, kSecReturnData)
            assertEquals(
                CFBooleanGetTypeID(),
                CFGetTypeID(returnData),
                "kSecReturnData must be a CFBoolean, or SecItemCopyMatching answers -50",
            )
            assertEquals(kCFBooleanTrue, returnData, "and it is CF's true itself")
            val limit = CFDictionaryGetValue(query, kSecMatchLimit)
            assertEquals(CFStringGetTypeID(), CFGetTypeID(limit))
            assertEquals(stringValue(kSecMatchLimitOne), stringValue(limit))
        } finally {
            CFRelease(query)
        }
    }

    @Test
    fun `the item's identity is in every query`() {
        val query = keychainQuery("eg.seero.test", "default")
        try {
            assertEquals(stringValue(kSecClassGenericPassword), stringValue(CFDictionaryGetValue(query, kSecClass)))
            assertEquals("eg.seero.test", stringValue(CFDictionaryGetValue(query, kSecAttrService)))
            assertEquals("default", stringValue(CFDictionaryGetValue(query, kSecAttrAccount)))
        } finally {
            CFRelease(query)
        }
    }

    /** A CFString the dictionary holds, as a Kotlin string (retained first: the dictionary keeps its own reference). */
    private fun stringValue(value: kotlinx.cinterop.CPointer<*>?): String? =
        CFBridgingRelease(platform.CoreFoundation.CFRetain(value)) as? String
}
