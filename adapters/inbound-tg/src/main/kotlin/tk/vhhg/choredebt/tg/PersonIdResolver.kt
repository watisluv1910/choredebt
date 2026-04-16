package tk.vhhg.choredebt.tg

import org.springframework.boot.context.properties.ConfigurationProperties
import tk.vhhg.choredebt.model.PersonId

@ConfigurationProperties(prefix = "username")
class PersonIdResolver(private val id: Map<String, Int>) {
    fun resolve(username: String) = PersonId(this.id[username]!!)
}
