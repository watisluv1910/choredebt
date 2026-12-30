package tk.vhhg.choredebt.web

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * Browser-adapter settings bound from `web.*`.
 *
 * @param secureCookies when `true`, session cookies are marked `Secure`
 *        (see [WebAuthSupport]).
 * @param telegramBot username of the Telegram bot without `@`; blank hides the link that opens it.
 */
@ConfigurationProperties("web")
data class WebProperties(
    val secureCookies: Boolean = false,
    val telegramBot: String = "",
)
