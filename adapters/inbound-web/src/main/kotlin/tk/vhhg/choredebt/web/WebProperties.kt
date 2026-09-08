package tk.vhhg.choredebt.web

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * Browser-adapter settings bound from `web.*`.
 *
 * @param secureCookies when `true`, session cookies are marked `Secure`
 *        (see [WebAuthSupport]).
 */
@ConfigurationProperties("web")
data class WebProperties(
    val secureCookies: Boolean = false,
)
