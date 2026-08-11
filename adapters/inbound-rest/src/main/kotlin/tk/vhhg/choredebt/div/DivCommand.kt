package tk.vhhg.choredebt.div
import java.net.URLDecoder
class DivCommand(
    val name: String,
    private val parts: Map<String, String>
) {
    constructor(str: String) : this(
        str.substringBefore("/"),
        buildMap {
            val parts = str.split("/")
            for (i in 1 until parts.size-1) {
                put(parts[i], URLDecoder.decode(parts[i+1], Charsets.UTF_8))
            }
        }
    )

    constructor(name: String, builderAction: MutableMap<String, String>.() -> Unit) : this(
        name,
        mutableMapOf<String, String>().apply(builderAction)
    )

    operator fun get(part: String): String? = parts[part]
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