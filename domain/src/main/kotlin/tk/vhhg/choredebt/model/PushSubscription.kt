package tk.vhhg.choredebt.model

/**
 * Represents one browser that agreed to show notifications.
 *
 * - `endpoint` – address at the browser vendor's push service; unique per browser.
 * - `publicKey` / `secret` – base64url keys (`p256dh` and `auth`) that encrypt
 *   messages for this browser, so the push service cannot read them.
 *
 */
data class PushSubscription(
    val personId: PersonId,
    val endpoint: String,
    val publicKey: String,
    val secret: String,
)
