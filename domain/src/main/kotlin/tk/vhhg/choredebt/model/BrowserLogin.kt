package tk.vhhg.choredebt.model

/**
 * Represents a browser login that waits for the identity provider's answer.
 *
 * The browser keeps the three secrets and brings them back with the answer:
 *
 * - `url` – provider page to open.
 * - `state` – ties the answer to the browser that asked for it.
 * - `nonce` – ties the issued ID token to this login.
 * - `codeVerifier` – PKCE secret; without it an intercepted code is useless.
 *
 */
data class BrowserLogin(
    val url: String,
    val state: String,
    val nonce: String,
    val codeVerifier: String,
)
