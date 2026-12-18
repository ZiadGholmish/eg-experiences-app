package eg.seero.feature.hostworkspace.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** MW2-M1: the app checks a pasted invite link as seero-be's `GroupInviteLink` does, on both platforms' regex engines. */
class GroupInviteLinkTest {
    private val canonical = "https://chat.whatsapp.com/AbCdEfGhIjKlMnOpQrStUv"

    @Test
    fun `WhatsApp's own spellings are taken and written back canonical`() {
        listOf(
            canonical,
            "http://chat.whatsapp.com/AbCdEfGhIjKlMnOpQrStUv",
            "HTTPS://CHAT.WHATSAPP.COM/AbCdEfGhIjKlMnOpQrStUv",
            "https://chat.whatsapp.com/AbCdEfGhIjKlMnOpQrStUv/",
            "https://chat.whatsapp.com/invite/AbCdEfGhIjKlMnOpQrStUv",
            "https://chat.whatsapp.com/Invite/AbCdEfGhIjKlMnOpQrStUv",
            "https://chat.whatsapp.com/AbCdEfGhIjKlMnOpQrStUv?mode=r_c",
            "https://chat.whatsapp.com/AbCdEfGhIjKlMnOpQrStUv/?mode=ems_copy_t",
            "  $canonical \n",
        ).forEach { assertEquals(canonical, GroupInviteLink.canonical(it), it) }
    }

    @Test
    fun `the code's case is kept and its length bounds are the server's`() {
        val sixteen = "aB3dEfGhIjKlMnOp"
        assertEquals("https://chat.whatsapp.com/$sixteen", GroupInviteLink.canonical("https://chat.whatsapp.com/$sixteen"))
        val sixtyFour = "a".repeat(64)
        assertEquals("https://chat.whatsapp.com/$sixtyFour", GroupInviteLink.canonical("https://chat.whatsapp.com/$sixtyFour"))
        assertNull(GroupInviteLink.canonical("https://chat.whatsapp.com/${"a".repeat(15)}"))
        assertNull(GroupInviteLink.canonical("https://chat.whatsapp.com/${"a".repeat(65)}"))
    }

    @Test
    fun `anything that could send travellers elsewhere is refused`() {
        listOf(
            "",
            "chat.whatsapp.com/AbCdEfGhIjKlMnOpQrStUv",
            "ftp://chat.whatsapp.com/AbCdEfGhIjKlMnOpQrStUv",
            "https://chat.whatsapp.com.example/AbCdEfGhIjKlMnOpQrStUv",
            "https://evil.chat.whatsapp.com/AbCdEfGhIjKlMnOpQrStUv",
            "https://chat.whatsapp.com@example.com/AbCdEfGhIjKlMnOpQrStUv",
            "https://user@chat.whatsapp.com/AbCdEfGhIjKlMnOpQrStUv",
            "https://chat.whatsapp.com:8443/AbCdEfGhIjKlMnOpQrStUv",
            "https://chat.whatsapp.com/AbCdEfGhIjKlMnOpQrStUv/extra",
            "https://chat.whatsapp.com/AbCdEfGh-IjKlMnOpQrStUv",
            "https://chat.whatsapp.com/AbCdEfGhIjKlMnOpQrStUv#x",
            "https://wa.me/201066312210",
            "https://chat.whatsapp.com/AbCdEfGhIjKlMnOpQrStUv?mode=${"x".repeat(200)}",
        ).forEach { assertNull(GroupInviteLink.canonical(it), it) }
    }
}
