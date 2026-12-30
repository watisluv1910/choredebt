package tk.vhhg.choredebt.model

/**
 * Represents a short notification shown by the device even when the app is closed.
 *
 * - `page` – path of the page to open when the notification is tapped.
 * - `topic` – a newer message with the same topic replaces the older one; up to
 *   32 characters from `A-Z`, `a-z`, `0-9`, `-`, and `_`.
 *
 */
data class PushMessage(
    val title: String,
    val body: String,
    val page: String,
    val topic: String,
)
