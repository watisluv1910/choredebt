package tk.vhhg.choredebt.service

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.model.Gender
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.GroupMembersChangedPort
import tk.vhhg.choredebt.port.NoOpGroupMembersChangedPort
import tk.vhhg.choredebt.port.PersonRepository

/**
 * Application service that changes how a person is called in debts and reminders.
 */
@Service
class UpdatePersonProfileService(
    private val personRepository: PersonRepository,
    private val liveUpdates: GroupMembersChangedPort = NoOpGroupMembersChangedPort,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Store display name, dative form, and grammatical gender.
     *
     * A blank dative falls back to the name. Live-update listeners are notified
     * only after a successful commit.
     *
     * @param personId person changing their own profile.
     * @param name     display name; blank or longer than [MAX_NAME_LENGTH] is rejected.
     * @param dative   form used in “owes X” copy.
     * @param gender   grammatical gender used by verbs.
     *
     * @return `true` when the profile was saved.
     */
    @Transactional
    operator fun invoke(personId: PersonId, name: String, dative: String, gender: Gender): Boolean {
        val groupId = personRepository[personId]?.groupId ?: return false
        val storedName = name.trim()
        val storedDative = dative.trim().ifEmpty { storedName }
        if (storedName.isEmpty() || maxOf(storedName.length, storedDative.length) > MAX_NAME_LENGTH) return false
        if (!personRepository.updateProfile(personId, storedName, storedDative, gender)) return false

        notifyGroupMembersChanged(liveUpdates, groupId, refreshSplitter = true)
        log.info(AppMarkers.SETTINGS) { "profile saved person=${personId.value}" }
        return true
    }

    companion object {
        /**
         * Longest accepted name.
         */
        const val MAX_NAME_LENGTH = 64
    }
}
