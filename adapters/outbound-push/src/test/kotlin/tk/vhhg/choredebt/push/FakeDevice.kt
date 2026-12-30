package tk.vhhg.choredebt.push

import com.sun.net.httpserver.HttpServer
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.PushSubscription
import java.math.BigInteger
import java.net.InetSocketAddress
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Browser and its push service in one: receives requests and decrypts them as RFC 8291 describes.
 */
internal class FakeDevice(
    personId: Int,
    private val status: Int = 201,
    private val beforeAnswer: (requestNumber: Int) -> Unit = {},
) : AutoCloseable {

    data class Request(val headers: Map<String, String>, val body: ByteArray)

    private val keys = KeyPairGenerator.getInstance("EC")
        .apply { initialize(ECGenParameterSpec("secp256r1")) }
        .generateKeyPair()
    private val point = rawPoint(keys.public as ECPublicKey)
    private val secret = ByteArray(16).also(SecureRandom()::nextBytes)
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        .apply { executor = Executors.newCachedThreadPool { Thread(it).apply { isDaemon = true } } }
    private val received = AtomicInteger()

    val origin = "http://127.0.0.1:${server.address.port}"
    val requests = CopyOnWriteArrayList<Request>()
    val subscription = PushSubscription(PersonId(personId), "$origin/device", encode(point), encode(secret))

    init {
        server.createContext("/") { exchange ->
            val request = Request(
                exchange.requestHeaders.mapValues { it.value.first() },
                exchange.requestBody.readAllBytes(),
            )
            beforeAnswer(received.incrementAndGet())
            requests += request
            exchange.sendResponseHeaders(status, -1)
            exchange.close()
        }
        server.start()
    }

    fun decrypt(body: ByteArray): String {
        val salt = body.copyOfRange(0, 16)
        val sender = body.copyOfRange(21, 21 + body[20].toInt())
        val shared = KeyAgreement.getInstance("ECDH").run {
            init(keys.private)
            doPhase(publicKey(sender), true)
            generateSecret()
        }
        val input = hkdf(secret, shared, "WebPush: info\u0000".toByteArray() + point + sender, 32)
        val key = hkdf(salt, input, "Content-Encoding: aes128gcm\u0000".toByteArray(), 16)
        val nonce = hkdf(salt, input, "Content-Encoding: nonce\u0000".toByteArray(), 12)
        val record = Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            doFinal(body.copyOfRange(21 + sender.size, body.size))
        }
        check(record.last() == 2.toByte()) { "the last record ends with 0x02" }
        return record.copyOf(record.size - 1).decodeToString()
    }

    override fun close() = server.stop(0)

    private fun hkdf(salt: ByteArray, input: ByteArray, info: ByteArray, length: Int): ByteArray =
        hmac(hmac(salt, input), info + 1).copyOf(length)

    private fun hmac(key: ByteArray, data: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(key, "HmacSHA256"))
        doFinal(data)
    }

    companion object {
        fun encode(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

        fun publicKey(raw: ByteArray): ECPublicKey {
            val curve = KeyPairGenerator.getInstance("EC")
                .apply { initialize(ECGenParameterSpec("secp256r1")) }
                .generateKeyPair().public as ECPublicKey
            val point = ECPoint(BigInteger(1, raw.copyOfRange(1, 33)), BigInteger(1, raw.copyOfRange(33, 65)))
            return KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(point, curve.params)) as ECPublicKey
        }

        private fun rawPoint(key: ECPublicKey): ByteArray =
            byteArrayOf(4) + coordinate(key.w.affineX) + coordinate(key.w.affineY)

        fun coordinate(value: BigInteger): ByteArray {
            val bytes = value.toByteArray().dropWhile { it == 0.toByte() }.toByteArray()
            return ByteArray(32 - bytes.size) + bytes
        }
    }
}
