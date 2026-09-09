package tk.vhhg.choredebt.log

import org.slf4j.MDC
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.PersonId

/**
 * SLF4J MDC keys for the current person and group.
 */
object LogContext {
    const val PERSON_ID = "personId"
    const val GROUP_ID = "groupId"

    fun setPerson(personId: PersonId?) {
        if (personId == null) MDC.remove(PERSON_ID) else MDC.put(PERSON_ID, personId.value.toString())
    }

    fun setGroup(groupId: GroupId?) {
        if (groupId == null) MDC.remove(GROUP_ID) else MDC.put(GROUP_ID, groupId.value.toString())
    }

    fun clear() {
        MDC.remove(PERSON_ID)
        MDC.remove(GROUP_ID)
    }
}

/** Truncate free-text fields so DEBUG/INFO payloads stay cheap. */
fun String.forLog(max: Int = 80): String =
    if (length <= max) this else take(max) + "…"

