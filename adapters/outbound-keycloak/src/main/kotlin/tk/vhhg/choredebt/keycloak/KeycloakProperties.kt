package tk.vhhg.choredebt.keycloak

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * Keycloak realm and client bound from `keycloak.*`.
 *
 * @param publicUrl    address of Keycloak as seen by browsers; also the token issuer.
 * @param internalUrl  address this process uses for tokens, keys, and accounts; blank means `publicUrl`.
 * @param realm        realm that owns the accounts.
 * @param clientId     confidential client of this app.
 * @param clientSecret secret of that client.
 */
@ConfigurationProperties("keycloak")
data class KeycloakProperties(
    val publicUrl: String,
    val internalUrl: String = "",
    val realm: String = "choredebt",
    val clientId: String = "choredebt",
    val clientSecret: String,
) {
    /** Expected `iss` claim, also the base of every page shown to people. */
    val issuer: String get() = "${publicUrl.trimEnd('/')}/realms/$realm"

    /**
     * OpenID Connect endpoint called by this process.
     *
     * @param name last path segment: `token`, `certs`, or `logout`.
     *
     * @return absolute URL.
     */
    fun endpoint(name: String): String = "$serverUrl/realms/$realm/protocol/openid-connect/$name"

    /**
     * Admin API resource of the realm.
     *
     * @param path resource path such as `users`.
     *
     * @return absolute URL.
     */
    fun adminEndpoint(path: String): String = "$serverUrl/admin/realms/$realm/$path"

    private val serverUrl: String get() = internalUrl.ifBlank { publicUrl }.trimEnd('/')
}
