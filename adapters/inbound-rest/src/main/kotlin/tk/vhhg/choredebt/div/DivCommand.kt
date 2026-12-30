package tk.vhhg.choredebt.div
import java.net.URLDecoder

/**
 * Path-form command used by `PATCH /div` and `POST /div/command`.
 *
 * Wire format is `name/key/value/key/value/...` with values URL-decoded.
 * Typical names: `lr` (auth), `split`, `each`, `logout`.
 *
 * @param name first path segment (command id)
 * @param parts remaining key/value pairs
 */
class DivCommand(
    val name: String,
    private val parts: Map<String, String>
) {
    /**
     * Parses a path string into [name] and [get].
     *
     * Keys and values alternate, so a value equal to some key name stays a value.
     *
     * @param str raw body, e.g. `lr/lr/l/username/alice/password/secret/grp/`
     */
    constructor(str: String) : this(
        str.substringBefore("/"),
        buildMap {
            val parts = str.split("/")
            for (i in 1 until parts.size-1 step 2) {
                put(parts[i], URLDecoder.decode(parts[i+1], Charsets.UTF_8))
            }
        }
    )

    /**
     * Returns a decoded path part, or `null` if absent.
     *
     * @param part key such as `username`, `amount`, `ids`
     *
     * @return decoded value
     */
    operator fun get(part: String): String? = parts[part]

    /**
     * DivKit download URL for this command: `div-action://download?url=` plus
     * `/key/@{encodeUri(value)}` segments.
     */
    val action: String get() = buildString {
        append("div-action://download?url=$name")
        for (part in parts) {
            append("/")
            append(part.key)
            append("/@{encodeUri(")
            append(part.value)
            append(")}")
        }
    }
}
