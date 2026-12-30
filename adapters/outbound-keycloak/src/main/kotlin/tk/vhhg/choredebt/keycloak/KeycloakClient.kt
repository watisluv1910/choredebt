package tk.vhhg.choredebt.keycloak

import com.fasterxml.jackson.annotation.JsonProperty
import org.springframework.http.HttpStatusCode
import org.springframework.http.MediaType
import org.springframework.http.client.ClientHttpResponse
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.RestClient
import org.springframework.web.client.body
import tools.jackson.databind.json.JsonMapper
import java.net.http.HttpClient
import java.time.Duration

/**
 * Tokens issued by the token endpoint.
 *
 * @param accessToken  JWT used as `Authorization: Bearer`.
 * @param refreshToken token that prolongs the session; absent for the service account.
 * @param idToken      proof of a browser login; present only for scope `openid`.
 */
internal data class TokenResponse(
    @JsonProperty("access_token")
    val accessToken: String,
    @JsonProperty("refresh_token")
    val refreshToken: String? = null,
    @JsonProperty("id_token")
    val idToken: String? = null,
)

/** Account found through the Admin API. */
internal data class KeycloakUser(
    val id: String,
)

/**
 * Represents a request that Keycloak understood and refused.
 *
 * @param status HTTP status.
 * @param error  OAuth error, Admin API error message, or an empty string.
 * @param field  account attribute that failed validation, if any.
 */
internal class KeycloakRejection(
    val status: Int,
    val error: String,
    val field: String? = null,
) : RuntimeException("Keycloak answered $status $error")

/**
 * Talks to the token endpoint and the Admin API of the realm.
 *
 * A refusal becomes [KeycloakRejection]; timeouts and server errors surface as
 * [org.springframework.web.client.RestClientException]. Accounts are managed
 * with the client's own service account.
 *
 */
@Component
internal class KeycloakClient(
    private val properties: KeycloakProperties,
) {
    private val json = JsonMapper.builder().build()

    private val http = RestClient.builder()
        .requestFactory(
            JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build())
                .apply { setReadTimeout(READ_TIMEOUT) },
        )
        .defaultStatusHandler(HttpStatusCode::is4xxClientError) { _, response -> throw rejection(response) }
        .build()

    /**
     * Ask the token endpoint for tokens.
     *
     * @param grantType  OAuth `grant_type`.
     * @param parameters parameters of that grant.
     *
     * @return issued tokens.
     */
    fun tokens(grantType: String, vararg parameters: Pair<String, String>): TokenResponse =
        postForm("token", "grant_type" to grantType, *parameters)
            .body<TokenResponse>()
            ?: error("empty token response")

    /**
     * End the session behind a refresh token.
     *
     * @param refreshToken current refresh token.
     */
    fun logout(refreshToken: String) {
        postForm("logout", "refresh_token" to refreshToken).toBodilessEntity()
    }

    /**
     * Create an enabled account with a permanent password.
     *
     * @param username login name.
     * @param password plaintext password.
     */
    fun createUser(username: String, password: String) {
        http.post()
            .uri(properties.adminEndpoint("users"))
            .headers { it.setBearerAuth(serviceToken()) }
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                mapOf(
                    "username" to username,
                    "enabled" to true,
                    "credentials" to listOf(
                        mapOf("type" to "password", "value" to password, "temporary" to false),
                    ),
                )
            )
            .retrieve()
            .toBodilessEntity()
    }

    /**
     * Mail a link that lets the owner of an account set a new password.
     *
     * @param username login name.
     *
     * @return `false` when there is no such account.
     */
    fun mailPasswordReset(username: String): Boolean {
        val token = serviceToken()
        val user = http.get()
            .uri(properties.adminEndpoint("users?exact=true&username={username}"), username)
            .headers { it.setBearerAuth(token) }
            .retrieve()
            .body<List<KeycloakUser>>()
            ?.firstOrNull()
            ?: return false
        http.put()
            .uri(properties.adminEndpoint("users/{id}/execute-actions-email"), user.id)
            .headers { it.setBearerAuth(token) }
            .contentType(MediaType.APPLICATION_JSON)
            .body(listOf("UPDATE_PASSWORD"))
            .retrieve()
            .toBodilessEntity()
        return true
    }

    private fun serviceToken(): String = tokens("client_credentials", "scope" to ADMIN_SCOPE).accessToken

    private fun postForm(endpoint: String, vararg parameters: Pair<String, String>): RestClient.ResponseSpec {
        val form = LinkedMultiValueMap<String, String>()
        form.add("client_id", properties.clientId)
        form.add("client_secret", properties.clientSecret)
        parameters.forEach { (name, value) -> form.add(name, value) }
        return http.post()
            .uri(properties.endpoint(endpoint))
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .body(form)
            .retrieve()
    }

    private fun rejection(response: ClientHttpResponse): KeycloakRejection {
        val body = runCatching { json.readTree(response.body) }.getOrNull()
        val error = body?.path("error")?.asString("").orEmpty()
        val description = body?.path("error_description")?.asString("").orEmpty()
        val message = body?.path("errorMessage")?.asString("").orEmpty()
        return KeycloakRejection(
            status = response.statusCode.value(),
            error = listOf(error, description, message).filter { it.isNotBlank() }.joinToString(": "),
            field = body?.path("field")?.asString("")?.ifBlank { null },
        )
    }

    private companion object {
        /** Client scope the Admin API requires since Keycloak 26.8.2. */
        const val ADMIN_SCOPE = "kc-admin-api"
        val CONNECT_TIMEOUT: Duration = Duration.ofSeconds(3)
        val READ_TIMEOUT: Duration = Duration.ofSeconds(10)
    }
}
