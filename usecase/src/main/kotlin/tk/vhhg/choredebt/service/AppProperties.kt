package tk.vhhg.choredebt.service

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * Settings shared by every adapter, bound from `app.*`.
 *
 * @param publicUrl address people open in a browser, without a trailing slash.
 */
@ConfigurationProperties("app")
data class AppProperties(
    val publicUrl: String = "http://localhost:8080",
) {
    /**
     * Address of a page as seen from outside.
     *
     * @param path absolute path such as `/login/callback`.
     *
     * @return [publicUrl] followed by `path`.
     */
    fun url(path: String): String = publicUrl.trimEnd('/') + path

    /**
     * Link that invites people to a group.
     *
     * @param token [token][tk.vhhg.choredebt.model.GroupInvitation.token] of the invitation.
     *
     * @return address of the invitation page.
     */
    fun invitationUrl(token: String): String = url("/invite/$token")
}
