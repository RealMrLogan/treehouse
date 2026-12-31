package io.github.realmrlogan.treehouse.device

import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Proves to the other side that both know the same short code, without giving it away, and agrees on a key. This is the
 * variant of SPAKE2 that Android's wireless debugging uses, which comes from BoringSSL's spake25519.cc.
 *
 * It does not hide its timing. The code is only good for one try and shows on this same device, so nothing is lost.
 */
class Spake2(private val client: Boolean, password: ByteArray, random: SecureRandom = SecureRandom()) {
    private val hash = sha512(password)
    private val secret = BigInteger(512, random).mod(ORDER).shiftLeft(3)

    /** A multiple of eight, so that the points M and N need no other care. */
    private val scalar = fromBytes(hash).mod(ORDER).let { it + ORDER * (it * ORDER.modInverse(EIGHT)).negate().mod(EIGHT) }

    /** What the other side has to receive. */
    val message: ByteArray = (BASE * secret + (if (client) M else N) * scalar).encode()

    /** The key, which is only the same on both sides if the passwords were. */
    fun key(theirs: ByteArray): ByteArray {
        val point = Point.decode(theirs) ?: throw GeneralSecurityException("Not a point")
        val shared = (point + -((if (client) N else M) * scalar)) * secret
        val digest = MessageDigest.getInstance("SHA-512")
        val messages = if (client) listOf(message, theirs) else listOf(theirs, message)
        (listOf(CLIENT, SERVER) + messages + listOf(shared.encode(), hash)).forEach {
            digest.update(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(it.size.toLong()).array())
            digest.update(it)
        }
        return digest.digest()
    }

    /** A point on the curve edwards25519. */
    private class Point(val x: BigInteger, val y: BigInteger) {
        operator fun unaryMinus() = Point(x.negate().mod(P), y)

        operator fun plus(other: Point): Point {
            val product = D * x * other.x * y * other.y
            return Point(
                ((x * other.y + other.x * y) * (ONE + product).modInverse(P)).mod(P),
                ((y * other.y + x * other.x) * (ONE - product).modInverse(P)).mod(P),
            )
        }

        operator fun times(factor: BigInteger): Point {
            var result = Point(BigInteger.ZERO, ONE)
            for (bit in factor.bitLength() - 1 downTo 0) {
                result += result
                if (factor.testBit(bit)) result += this
            }
            return result
        }

        fun encode(): ByteArray {
            val number = if (x.testBit(0)) y.setBit(255) else y
            val bytes = number.toByteArray().reversedArray()
            return bytes.copyOf(32)
        }

        companion object {
            fun decode(bytes: ByteArray): Point? {
                if (bytes.size != 32) return null
                val number = fromBytes(bytes)
                val y = number.clearBit(255)
                if (y >= P) return null
                val square = ((y * y - ONE) * (D * y * y + ONE).modInverse(P)).mod(P)
                var x = square.modPow((P + 3.toBigInteger()) / EIGHT, P)
                if ((x * x - square).mod(P).signum() != 0) x = (x * ROOT).mod(P)
                if ((x * x - square).mod(P).signum() != 0) return null
                if (x.testBit(0) != number.testBit(255)) x = (P - x).mod(P)
                return Point(x, y)
            }
        }
    }

    private companion object {
        val ONE: BigInteger = BigInteger.ONE
        val EIGHT: BigInteger = BigInteger.valueOf(8)
        val P: BigInteger = ONE.shiftLeft(255) - BigInteger.valueOf(19)
        val ORDER: BigInteger = ONE.shiftLeft(252) + BigInteger("27742317777372353535851937790883648493")
        val D: BigInteger = (BigInteger.valueOf(-121665) * BigInteger.valueOf(121666).modInverse(P)).mod(P)

        /** The square root of -1. */
        val ROOT: BigInteger = BigInteger.TWO.modPow((P - ONE) / BigInteger.valueOf(4), P)
        val BASE = point("5866666666666666666666666666666666666666666666666666666666666666")
        val M = point("5ada7e4bf6ddd9adb6626d32131c6b5c51a1e347a3478f53cfcf441b88eed12e")
        val N = point("10e3df0ae37d8e7a99b5fe74b44672103dbddcbd06af680d71329a11693bc778")
        val CLIENT = "adb pair client\u0000".toByteArray()
        val SERVER = "adb pair server\u0000".toByteArray()

        fun point(hex: String) = checkNotNull(Point.decode(hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()))
        fun sha512(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-512").digest(bytes)
        fun fromBytes(littleEndian: ByteArray) = BigInteger(1, littleEndian.reversedArray())
    }
}
