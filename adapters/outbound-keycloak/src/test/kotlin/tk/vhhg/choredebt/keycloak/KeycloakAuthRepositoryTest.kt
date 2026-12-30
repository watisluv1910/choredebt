package tk.vhhg.choredebt.keycloak

import com.nimbusds.jose.jwk.gen.RSAKeyGenerator
import org.springframework.web.util.UriComponentsBuilder
import tk.vhhg.choredebt.model.AuthResult
import tk.vhhg.choredebt.model.BrowserLogin
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Identity
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.IdentityRepository
import tk.vhhg.choredebt.service.SignInService
import java.security.MessageDigest
import java.time.Instant
import java.util.Base64
import java.util.Date
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KeycloakAuthRepositoryTest {

    private val keycloak = FakeKeycloak()
    private val people = FakeIdentityRepository()
    private val auth = KeycloakAuthRepository(
        KeycloakClient(keycloak.properties),
        KeycloakTokenVerifier(keycloak.properties),
        keycloak.properties,
        people,
        SignInService(people),
    )

    @AfterTest
    fun tearDown() = keycloak.close()

    @Test
    fun beginSendsBrowserToThePublicAddressWithPkce() {
        val login = auth.begin(CALLBACK, registration = false)
        val query = UriComponentsBuilder.fromUriString(login.url).build().queryParams

        assertTrue(login.url.startsWith("https://auth.example.com/realms/choredebt/protocol/openid-connect/auth?"))
        assertEquals("code", query.getFirst("response_type"))
        assertEquals("https%3A%2F%2Fhome.example.com%2Flogin%2Fcallback", query.getFirst("redirect_uri"))
        assertEquals(login.state, query.getFirst("state"))
        assertEquals(login.nonce, query.getFirst("nonce"))
        assertEquals("S256", query.getFirst("code_challenge_method"))
        val digest = MessageDigest.getInstance("SHA-256").digest(login.codeVerifier.toByteArray())
        assertEquals(Base64.getUrlEncoder().withoutPadding().encodeToString(digest), query.getFirst("code_challenge"))
        assertFalse(login.url.contains(login.codeVerifier))
        assertNull(query.getFirst("prompt"))
        assertNotEquals(login.state, auth.begin(CALLBACK, registration = false).state)
    }

    @Test
    fun registrationOpensTheRegistrationForm() {
        assertTrue(auth.begin(CALLBACK, registration = true).url.contains("prompt=create"))
    }

    @Test
    fun completeExchangesCodeAndCreatesPersonOnce() {
        val login = pendingLogin()
        keycloak.answerTokens(
            accessToken = "access",
            idToken = keycloak.idToken(login.nonce) { claim("given_name", "Алиса") },
        )

        assertEquals(AuthResult.Success("access" to "refresh"), auth.complete("code-1", CALLBACK, login))
        assertEquals(AuthResult.Success("access" to "refresh"), auth.complete("code-2", CALLBACK, login))

        assertEquals(listOf(Identity("sub-1", "alice", "Алиса")), people.created)
        val form = keycloak.tokenRequests("authorization_code").first().form
        assertEquals("code-1", form["code"])
        assertEquals(CALLBACK, form["redirect_uri"])
        assertEquals("verifier", form["code_verifier"])
        assertEquals("choredebt", form["client_id"])
        assertEquals("secret", form["client_secret"])
    }

    @Test
    fun completeRejectsIdTokenOfAnotherLogin() {
        val login = pendingLogin()
        val rejected = mapOf(
            "nonce" to keycloak.idToken("other-nonce"),
            "audience" to keycloak.idToken(login.nonce) { audience("somebody-else") },
            "access token" to keycloak.accessToken { claim("nonce", login.nonce); audience("choredebt") },
        )
        for ((reason, idToken) in rejected) {
            keycloak.answerTokens(idToken = idToken)
            assertEquals(AuthResult.LoginExpired, auth.complete("code", CALLBACK, login), reason)
        }
        assertTrue(people.created.isEmpty())
    }

    @Test
    fun completeReportsRefusedCode() {
        keycloak.answers["/token"] = 400 to """{"error":"invalid_grant","error_description":"Code not valid"}"""
        assertEquals(AuthResult.LoginExpired, auth.complete("code", CALLBACK, pendingLogin()))
    }

    @Test
    fun usernameOfAnUnmigratedPersonIsNotTakenOver() {
        people.reserved += "alice"
        keycloak.answerTokens()
        assertEquals(AuthResult.UsernameTaken, auth.login("alice", "secret-pass"))
        assertTrue(people.created.isEmpty())
    }

    @Test
    fun loginForwardsCredentials() {
        keycloak.answerTokens()
        assertTrue(auth.login("alice", "p&ss=word") is AuthResult.Success)
        val form = keycloak.tokenRequests("password").single().form
        assertEquals("alice", form["username"])
        assertEquals("p&ss=word", form["password"])
    }

    @Test
    fun loginTellsWrongPasswordFromRestrictedAccount() {
        keycloak.answers["/token"] = 400 to """{"error":"invalid_grant","error_description":"Invalid user credentials"}"""
        assertEquals(AuthResult.PasswordIncorrect, auth.login("alice", "nope"))
        keycloak.answers["/token"] =
            400 to """{"error":"invalid_grant","error_description":"Account is not fully set up"}"""
        assertEquals(AuthResult.AccountRestricted, auth.login("alice", "secret-pass"))
    }

    @Test
    fun registerCreatesAccountWithServiceTokenAndSignsIn() {
        keycloak.answerTokens()
        keycloak.answers["/users"] = 201 to ""

        assertTrue(auth.register("newbie", "secret-pass") is AuthResult.Success)

        assertEquals("kc-admin-api", keycloak.tokenRequests("client_credentials").single().form["scope"])
        val creation = keycloak.requests.single { it.path.endsWith("/admin/realms/choredebt/users") }
        assertEquals("POST", creation.method)
        assertTrue(creation.authorization.orEmpty().startsWith("Bearer "))
        assertTrue(creation.body.contains("\"username\":\"newbie\""), creation.body)
        assertTrue(creation.body.contains("\"temporary\":false"), creation.body)
    }

    @Test
    fun registerExplainsRefusals() {
        keycloak.answerTokens()
        val refusals = mapOf(
            (409 to """{"errorMessage":"User exists with same username"}""") to AuthResult.UsernameTaken,
            (400 to """{"field":"username","errorMessage":"error-username-invalid-character"}""")
                to AuthResult.InvalidUsername,
            (400 to """{"error":"invalidPasswordMinLengthMessage","error_description":"too short"}""")
                to AuthResult.PasswordTooWeak,
        )
        for ((answer, expected) in refusals) {
            keycloak.answers["/users"] = answer
            assertEquals(expected, auth.register("newbie", "secret-pass"))
        }
        assertEquals(AuthResult.InvalidUsername, auth.register("-bad", "secret-pass"))
        people.reserved += "legacy"
        keycloak.requests.clear()
        assertEquals(AuthResult.UsernameTaken, auth.register("legacy", "secret-pass"))
        assertTrue(keycloak.requests.isEmpty(), "nothing is created for a person who waits for the migration")
        assertTrue(keycloak.tokenRequests("password").isEmpty())
    }

    @Test
    fun passwordResetMailsTheFoundAccount() {
        keycloak.answerTokens()
        keycloak.answers["/users"] = 200 to """[{"id":"u-1","username":"alice"}]"""
        keycloak.answers["/users/u-1/execute-actions-email"] = 204 to ""

        auth.requestPasswordReset("alice")

        val mail = keycloak.requests.single { it.path.endsWith("/execute-actions-email") }
        assertEquals("PUT", mail.method)
        assertEquals("""["UPDATE_PASSWORD"]""", mail.body)
        assertTrue(keycloak.requests.any { it.path.endsWith("/users?exact=true&username=alice") })
    }

    @Test
    fun refreshTellsFinishedSessionFromOutage() {
        keycloak.answerTokens(accessToken = "new-access", refreshToken = "new-refresh")
        assertEquals(AuthResult.Success("new-access" to "new-refresh"), auth.refresh("old"))
        keycloak.answers["/token"] = 400 to """{"error":"invalid_grant","error_description":"Session not active"}"""
        assertEquals(AuthResult.LoginExpired, auth.refresh("old"))
        keycloak.answers["/token"] = 401 to """{"error":"invalid_client","error_description":"Invalid client credentials"}"""
        assertEquals(AuthResult.Unavailable, auth.refresh("old"))
        assertEquals(AuthResult.Unavailable, auth.login("alice", "secret-pass"))
        keycloak.answers["/token"] = 429 to ""
        assertEquals(AuthResult.Unavailable, auth.refresh("old"))
        keycloak.answers["/token"] = 503 to "{}"
        assertEquals(AuthResult.Unavailable, auth.refresh("old"))
        keycloak.close()
        assertEquals(AuthResult.Unavailable, auth.refresh("old"))
    }

    @Test
    fun refusedAccountDoesNotStaySignedIn() {
        people.reserved += "alice"
        keycloak.answerTokens(refreshToken = "refused")
        keycloak.answers["/logout"] = 204 to ""

        assertEquals(AuthResult.UsernameTaken, auth.login("alice", "secret-pass"))

        assertEquals("refused", keycloak.requests.single { it.path.endsWith("/logout") }.form["refresh_token"])
    }

    @Test
    fun logoutEndsTheProviderSession() {
        keycloak.answers["/logout"] = 204 to ""
        auth.logout("refresh-1")
        assertEquals("refresh-1", keycloak.requests.single { it.path.endsWith("/logout") }.form["refresh_token"])
    }

    @Test
    fun accessTokenIdentifiesOnlySignedInPeople() {
        assertNull(auth.extractUsernameAndPersonId(keycloak.accessToken()))
        people.createPerson(Identity("sub-1", "alice", "Алиса"))
        assertEquals("alice" to PersonId(1), auth.extractUsernameAndPersonId(keycloak.accessToken()))
    }

    @Test
    fun foreignExpiredAndForgedTokensAreRejected() {
        people.createPerson(Identity("sub-1", "alice", "Алиса"))
        val past = Date.from(Instant.now().minusSeconds(3600))
        val rejected = mapOf(
            "expired" to keycloak.accessToken { expirationTime(past) },
            "issuer" to keycloak.accessToken { issuer("https://evil.example.com/realms/choredebt") },
            "client" to keycloak.accessToken { claim("azp", "another-client") },
            "id token" to keycloak.idToken("nonce"),
            "forged" to keycloak.token("sub-1", "alice", RSAKeyGenerator(2048).keyID("test-key").generate()) {
                claim("typ", "Bearer")
            },
            "garbage" to "not-a-jwt",
        )
        for ((reason, token) in rejected) {
            assertNull(auth.extractUsernameAndPersonId(token), reason)
        }
    }

    private fun pendingLogin() = BrowserLogin(url = "", state = "state", nonce = "nonce-1", codeVerifier = "verifier")

    private companion object {
        const val CALLBACK = "https://home.example.com/login/callback"
    }
}

private class FakeIdentityRepository : IdentityRepository {
    val created = mutableListOf<Identity>()
    val reserved = mutableSetOf<String>()
    private val bySubject = mutableMapOf<String, Person>()

    override fun findPerson(subject: String): Person? = bySubject[subject]

    override fun existsByUsername(username: String) = username in reserved

    override fun createPerson(identity: Identity): Person? {
        if (identity.username in reserved) return null
        created += identity
        return Person(
            id = PersonId(created.size),
            name = identity.name,
            groupId = GroupId(created.size),
            dative = identity.name,
            username = identity.username,
        ).also { bySubject[identity.subject] = it }
    }

    override fun updateUsername(personId: PersonId, username: String) = Unit
}
