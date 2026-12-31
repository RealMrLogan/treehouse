package io.github.realmrlogan.treehouse.device

import android.annotation.SuppressLint
import android.net.ssl.SSLSockets
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.math.BigInteger
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.GeneralSecurityException
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Principal
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager

/**
 * As much of `adb` as it takes to pair with this same device and run one command on it. The key lives only as long as
 * this object, so nothing can use the pairing again later.
 */
class Adb {
    private val keys: KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val tls = SSLContext.getInstance("TLSv1.3").apply {
        init(arrayOf(Identity(keys.private, certificate(keys))), arrayOf(AnyServer), null)
    }

    /** Pairs with the code on the screen of Android's wireless debugging. Fails if it is wrong. */
    @Throws(IOException::class, GeneralSecurityException::class)
    fun pair(port: Int, code: String) = secure(connect(port)).use { socket ->
        val input = DataInputStream(socket.inputStream)
        val bound = SSLSockets.exportKeyingMaterial(socket, "adb-label\u0000", null, 64)
            ?: throw IOException("No secure connection")
        val spake = Spake2(client = true, code.toByteArray() + bound)
        send(socket, SPAKE2, spake.message)
        val key = SecretKeySpec(hkdf(spake.key(receive(input, SPAKE2))), "AES")
        val about = byteArrayOf(0) + publicKey(keys.public as RSAPublicKey).toByteArray()
        send(socket, PEER_INFO, crypt(Cipher.ENCRYPT_MODE, key, about.copyOf(PEER_INFO_SIZE)))
        // Android closes the connection here when the code was wrong.
        crypt(Cipher.DECRYPT_MODE, key, receive(input, PEER_INFO))
        Unit
    }

    /** Runs [command] as the shell user and returns what it printed. */
    @Throws(IOException::class, GeneralSecurityException::class)
    fun run(port: Int, command: String): String {
        val plain = connect(port)
        plain.use {
            write(plain, CONNECT, VERSION, MAX_DATA, "host::features=cmd\u0000".toByteArray())
            read(DataInputStream(plain.inputStream), START_TLS)
            write(plain, START_TLS, TLS_VERSION, 0)
            secure(plain).use { socket ->
                val input = DataInputStream(socket.inputStream)
                read(input, CONNECT)
                write(socket, OPEN, 1, 0, "shell:$command\u0000".toByteArray())
                val output = ByteArrayOutputStream()
                while (true) {
                    val message = read(input)
                    when (message.command) {
                        WRITE -> {
                            output.write(message.data)
                            write(socket, OKAY, 1, message.first)
                        }
                        CLOSE -> return output.toString().trim()
                    }
                }
            }
        }
    }

    private fun connect(port: Int) = Socket().apply {
        soTimeout = 15_000
        connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port), 5_000)
    }

    private fun secure(socket: Socket) =
        (tls.socketFactory.createSocket(socket, "localhost", socket.port, true) as SSLSocket).apply { startHandshake() }

    private fun send(socket: Socket, type: Int, data: ByteArray) =
        socket.outputStream.write(byteArrayOf(1, type.toByte()) + ByteBuffer.allocate(4).putInt(data.size).array() + data)

    private fun receive(input: DataInputStream, type: Int): ByteArray {
        input.readByte()
        if (input.readByte().toInt() != type) throw IOException("Unexpected answer")
        val size = input.readInt()
        if (size !in 1..2 * PEER_INFO_SIZE) throw IOException("Unexpected size $size")
        return ByteArray(size).also(input::readFully)
    }

    /** Each side encrypts only one message, so that the counter that makes up the nonce is always zero. */
    private fun crypt(mode: Int, key: SecretKeySpec, data: ByteArray): ByteArray =
        Cipher.getInstance("AES/GCM/NoPadding").run {
            init(mode, key, GCMParameterSpec(128, ByteArray(12)))
            doFinal(data)
        }

    private class Message(val command: Int, val first: Int, val data: ByteArray)

    private fun write(socket: Socket, command: Int, first: Int, second: Int, data: ByteArray = ByteArray(0)) {
        val header = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(command).putInt(first).putInt(second).putInt(data.size)
        header.putInt(data.sumOf { it.toInt() and 0xff }).putInt(command.inv())
        socket.outputStream.write(header.array() + data)
    }

    private fun read(input: DataInputStream, expected: Int? = null): Message {
        val header = ByteBuffer.wrap(ByteArray(24).also(input::readFully)).order(ByteOrder.LITTLE_ENDIAN)
        val command = header.getInt(0)
        val size = header.getInt(12)
        if (size !in 0..MAX_DATA || expected != null && command != expected) throw IOException("Unexpected answer")
        return Message(command, header.getInt(4), ByteArray(size).also(input::readFully))
    }

    private class Identity(private val key: PrivateKey, private val certificate: X509Certificate) : X509ExtendedKeyManager() {
        override fun chooseClientAlias(types: Array<String>, issuers: Array<Principal>?, socket: Socket?) = "adb"
        override fun chooseEngineClientAlias(types: Array<String>, issuers: Array<Principal>?, engine: SSLEngine?) = "adb"
        override fun getCertificateChain(alias: String) = arrayOf(certificate)
        override fun getPrivateKey(alias: String) = key
        override fun getClientAliases(type: String, issuers: Array<Principal>?) = arrayOf("adb")
        override fun getServerAliases(type: String, issuers: Array<Principal>?) = null
        override fun chooseServerAlias(type: String, issuers: Array<Principal>?, socket: Socket?) = null
    }

    /** The connection never leaves the device, and the pairing code proves who is at the other end. */
    @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    private object AnyServer : X509TrustManager {
        override fun checkClientTrusted(chain: Array<X509Certificate>, type: String) = Unit
        override fun checkServerTrusted(chain: Array<X509Certificate>, type: String) = Unit
        override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
    }

    companion object {
        private const val SPAKE2 = 0
        private const val PEER_INFO = 1
        private const val PEER_INFO_SIZE = 8192
        private const val VERSION = 0x01000001
        private const val TLS_VERSION = 0x01000000
        private const val MAX_DATA = 256 * 1024
        private val CONNECT = command("CNXN")
        private val START_TLS = command("STLS")
        private val OPEN = command("OPEN")
        private val OKAY = command("OKAY")
        private val WRITE = command("WRTE")
        private val CLOSE = command("CLSE")

        private fun command(name: String) = ByteBuffer.wrap(name.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).getInt()

        fun hkdf(secret: ByteArray): ByteArray {
            fun mac(key: ByteArray, data: ByteArray) =
                Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(key, "HmacSHA256")); doFinal(data) }
            return mac(mac(ByteArray(32), secret), "adb pairing_auth aes-128-gcm key".toByteArray() + 1).copyOf(16)
        }

        /** The format of ~/.android/adbkey.pub: numbers prepared for Android's old RSA code, and a name. */
        fun publicKey(key: RSAPublicKey): String {
            fun number(value: BigInteger) = value.toByteArray().reversedArray().copyOf(256)
            val word = BigInteger.ONE.shiftLeft(32)
            val data = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN)
            data.putInt(64).putInt(key.modulus.modInverse(word).negate().mod(word).toInt())
            data.put(number(key.modulus)).put(number(BigInteger.ONE.shiftLeft(4096).mod(key.modulus)))
            data.putInt(key.publicExponent.toInt())
            return Base64.getEncoder().encodeToString(data.array()) + " treehouse@localhost\u0000"
        }

        /** TLS wants the key in a certificate. Nobody checks what else is in there. */
        fun certificate(keys: KeyPair): X509Certificate {
            fun part(tag: Int, vararg contents: ByteArray): ByteArray {
                val content = contents.fold(ByteArray(0), ByteArray::plus)
                val size = content.size
                val length = if (size < 128) byteArrayOf(size.toByte()) else
                    byteArrayOf(0x82.toByte(), (size shr 8).toByte(), size.toByte())
                return byteArrayOf(tag.toByte()) + length + content
            }
            fun sequence(vararg contents: ByteArray) = part(0x30, *contents)
            fun time(value: String) = part(0x18, value.toByteArray())
            val sha256WithRsa = sequence(
                part(6, byteArrayOf(0x2a, 0x86.toByte(), 0x48, 0x86.toByte(), 0xf7.toByte(), 0x0d, 1, 1, 0x0b)),
                part(5),
            )
            val name = sequence(part(0x31, sequence(part(6, byteArrayOf(0x55, 4, 3)), part(0x0c, "Treehouse".toByteArray()))))
            val content = sequence(
                part(0xa0, part(2, byteArrayOf(2))),
                part(2, byteArrayOf(1)),
                sha256WithRsa,
                name,
                sequence(time("20200101000000Z"), time("20991231235959Z")),
                name,
                keys.public.encoded,
            )
            val signature = Signature.getInstance("SHA256withRSA").run {
                initSign(keys.private, SecureRandom())
                update(content)
                sign()
            }
            val all = sequence(content, sha256WithRsa, part(3, byteArrayOf(0) + signature))
            return CertificateFactory.getInstance("X.509").generateCertificate(all.inputStream()) as X509Certificate
        }
    }
}
