package tk.vhhg.choredebt.keycloak

import com.nimbusds.jose.JOSEObjectType
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.crypto.RSASSASigner
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.RSAKey
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.time.Instant
import java.util.Date

/**
 * Minimal Keycloak stand-in: signs real JWTs and answers with canned responses.
 */
internal class FakeKeycloak : AutoCloseable {

    data class Request(val method: String, val path: String, val authorization: String?, val body: String) {
        val form: Map<String, String>
            get() = body.split("&").filter { "=" in it }.associate {
                it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), Charsets.UTF_8)
            }
    }

    private val key: RSAKey = RSAKeyGenerator(2048).keyID("test-key").generate()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)

    val requests = mutableListOf<Request>()

    /** Answers by path suffix: status to JSON body. */
    val answers = mutableMapOf<String, Pair<Int, String>>()

    val properties = KeycloakProperties(
        publicUrl = "https://auth.example.com",
        internalUrl = "http://127.0.0.1:${server.address.port}",
        clientSecret = "secret",
    )

    init {
        server.createContext("/") { exchange -> handle(exchange) }
        server.start()
    }

    fun tokenRequests(grantType: String): List<Request> =
        requests.filter { it.path.endsWith("/token") && it.form["grant_type"] == grantType }

    fun answerTokens(accessToken: String = accessToken(), idToken: String? = null, refreshToken: String? = "refresh") {
        val fields = listOfNotNull(
            "\"access_token\":\"$accessToken\"",
            refreshToken?.let { "\"refresh_token\":\"$it\"" },
            idToken?.let { "\"id_token\":\"$it\"" },
        )
        answers["/token"] = 200 to "{${fields.joinToString(",")}}"
    }

    fun accessToken(
        subject: String = "sub-1",
        username: String = "alice",
        claims: JWTClaimsSet.Builder.() -> Unit = {},
    ): String = token(subject, username) {
        claim("typ", "Bearer")
        claims()
    }

    fun idToken(
        nonce: String,
        subject: String = "sub-1",
        username: String = "alice",
        claims: JWTClaimsSet.Builder.() -> Unit = {},
    ): String = token(subject, username) {
        claim("typ", "ID")
        audience("choredebt")
        claim("nonce", nonce)
        claims()
    }

    fun token(
        subject: String,
        username: String,
        signingKey: RSAKey = key,
        claims: JWTClaimsSet.Builder.() -> Unit,
    ): String {
        val now = Instant.now()
        val payload = JWTClaimsSet.Builder()
            .subject(subject)
            .issuer("https://auth.example.com/realms/choredebt")
            .issueTime(Date.from(now))
            .expirationTime(Date.from(now.plusSeconds(300)))
            .claim("azp", "choredebt")
            .claim("preferred_username", username)
            .apply(claims)
            .build()
        val header = JWSHeader.Builder(JWSAlgorithm.RS256).type(JOSEObjectType.JWT).keyID("test-key").build()
        return SignedJWT(header, payload).apply { sign(RSASSASigner(signingKey)) }.serialize()
    }

    override fun close() = server.stop(0)

    private fun handle(exchange: HttpExchange) {
        val path = exchange.requestURI.toString()
        requests += Request(
            method = exchange.requestMethod,
            path = path,
            authorization = exchange.requestHeaders.getFirst("Authorization"),
            body = exchange.requestBody.readAllBytes().decodeToString(),
        )
        val (status, body) = when {
            path.endsWith("/certs") -> 200 to JWKSet(key.toPublicJWK()).toString()
            else -> answers.entries.firstOrNull { path.substringBefore("?").endsWith(it.key) }?.value ?: (404 to "{}")
        }
        exchange.responseHeaders.add("Content-Type", "application/json")
        val bytes = body.toByteArray()
        exchange.sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        exchange.responseBody.use { if (bytes.isNotEmpty()) it.write(bytes) }
    }
}
