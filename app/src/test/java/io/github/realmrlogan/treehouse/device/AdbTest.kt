package io.github.realmrlogan.treehouse.device

import java.security.GeneralSecurityException
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey
import java.util.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class AdbTest {
    @Test
    fun `both sides get the same key from the same code`() {
        repeat(3) {
            val client = Spake2(client = true, "123456".toByteArray())
            val server = Spake2(client = false, "123456".toByteArray())
            assertArrayEquals(client.key(server.message), server.key(client.message))
        }
    }

    @Test
    fun `another code gives another key`() {
        val client = Spake2(client = true, "123456".toByteArray())
        val server = Spake2(client = false, "123457".toByteArray())
        assertFalse(client.key(server.message).contentEquals(server.key(client.message)))
    }

    @Test
    fun `an answer that is not a point is refused`() {
        val client = Spake2(client = true, "123456".toByteArray())
        assertThrows(GeneralSecurityException::class.java) { client.key(ByteArray(32) { -1 }) }
        assertThrows(GeneralSecurityException::class.java) { client.key(ByteArray(5)) }
    }

    @Test
    fun `the certificate and the public key are well formed`() {
        val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val certificate = Adb.certificate(keys)
        certificate.verify(keys.public)
        assertEquals(keys.public, certificate.publicKey)
        val text = Adb.publicKey(keys.public as RSAPublicKey)
        assertEquals(524, Base64.getDecoder().decode(text.substringBefore(' ')).size)
    }
}
