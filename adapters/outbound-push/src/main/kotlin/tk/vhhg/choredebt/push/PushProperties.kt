package tk.vhhg.choredebt.push

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * Web Push settings bound from `push.*`.
 *
 * The keys identify this server to push services. Devices are bound to them:
 * after a change people have to open the app once to receive messages again.
 *
 * @param publicKey    VAPID public key, base64url; blank turns notifications off.
 * @param privateKey   VAPID private key of the same pair, base64url.
 * @param allowedHosts push services of the supported browsers; `*.` stands for any subdomain.
 */
@ConfigurationProperties("push")
data class PushProperties(
    val publicKey: String = "",
    val privateKey: String = "",
    val allowedHosts: List<String> = listOf(
        "fcm.googleapis.com",
        "*.push.services.mozilla.com",
        "*.push.apple.com",
        "*.notify.windows.com",
    ),
) {
    init {
        require(publicKey.isBlank() == privateKey.isBlank()) {
            "push.public-key and push.private-key must be set together"
        }
    }

    /**
     * Tell whether the server may send requests to a host.
     *
     * @param host host name from an address supplied by a browser.
     *
     * @return `true` for the listed push services.
     */
    fun allows(host: String): Boolean = allowedHosts.any { allowed ->
        if (allowed.startsWith("*.")) {
            host.endsWith(allowed.removePrefix("*"), ignoreCase = true)
        } else {
            host.equals(allowed, ignoreCase = true)
        }
    }
}
