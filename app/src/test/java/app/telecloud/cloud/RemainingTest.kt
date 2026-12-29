package app.telecloud.cloud
import org.junit.Assert.*
import org.junit.Test
class RemainingTest {
    @Test fun docPreviewable() {
        assertTrue(isDocPreviewable("a.pdf")); assertTrue(isDocPreviewable("a.TXT"))
        assertTrue(isDocPreviewable("a.csv")); assertFalse(isDocPreviewable("a.zip"))
        assertFalse(isDocPreviewable("a.mp4"))
    }
    @Test fun recoveryWrapRoundTrip() {
        val vmk = VaultCrypto.newVaultKey(); val salt = VaultCrypto.newSalt()
        val wrapped = VaultCrypto.wrapVaultKey(vmk, "ABCD2345".toCharArray(), salt, 1000)
        assertArrayEquals(vmk, VaultCrypto.unwrapVaultKey(wrapped, "ABCD2345".toCharArray(), salt, 1000))
        assertThrows(Exception::class.java) { VaultCrypto.unwrapVaultKey(wrapped, "WRONGKEY".toCharArray(), salt, 1000) }
    }
}
