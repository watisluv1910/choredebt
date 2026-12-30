package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.AuthResult
import tk.vhhg.choredebt.model.BrowserLogin

/**
 * Authentication port for logins that happen on the identity provider's own pages.
 *
 * The app never sees the password: it sends the browser to
 * [BrowserLogin.url] and receives a one-time code back.
 *
 */
interface BrowserLoginPort {
    /**
     * Prepare a redirect to the provider.
     *
     * @param redirectUri  address the provider returns the browser to.
     * @param registration `true` to open the registration form instead of the login form.
     *
     * @return provider URL and the secrets to keep until the answer.
     */
    fun begin(redirectUri: String, registration: Boolean): BrowserLogin

    /**
     * Exchange the provider's one-time code for tokens.
     *
     * @param code        code from the provider's answer.
     * @param redirectUri same address that was passed to [begin].
     * @param login       secrets kept since [begin]; the caller has already compared `state`.
     *
     * @return [AuthResult.Success] with a token pair, or a failure such as
     *         [AuthResult.LoginExpired] or [AuthResult.UsernameTaken].
     */
    fun complete(code: String, redirectUri: String, login: BrowserLogin): AuthResult

    /**
     * Address where people change their password, email, and second factor.
     *
     * @return provider URL.
     */
    fun accountUrl(): String
}
