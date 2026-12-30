package tk.vhhg.choredebt.service.chore

import tk.vhhg.choredebt.model.Chore
import tk.vhhg.choredebt.model.ChoreEvent
import tk.vhhg.choredebt.model.ChoreEventId
import tk.vhhg.choredebt.model.ChoreId
import tk.vhhg.choredebt.model.ChoreLeaderboardEntry
import tk.vhhg.choredebt.model.ChoreResponsibility
import tk.vhhg.choredebt.model.GroupChoreSettings
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.ChoreEventRepository
import tk.vhhg.choredebt.port.ChoreRepository
import tk.vhhg.choredebt.port.GroupChoreSettingsRepository
import tk.vhhg.choredebt.port.TelegramIdentityRepository
import java.time.Instant

class MockChoreRepository : ChoreRepository {
    val chores = mutableListOf<Chore>()
    val responsibilities = mutableListOf<ChoreResponsibility>()
    private var nextId = 1L

    override fun create(chore: Chore): Chore {
        val saved = chore.copy(id = ChoreId(nextId++))
        chores += saved
        return saved
    }

    override fun update(chore: Chore): Chore {
        chores.removeAll { it.id == chore.id }
        chores += chore
        return chore
    }

    override fun find(choreId: ChoreId) = chores.find { it.id == choreId }

    override fun findByCode(groupId: GroupId, code: String) =
        chores.find { it.groupId == groupId && it.code == code }

    override fun listByGroup(groupId: GroupId, includeArchived: Boolean) =
        chores.filter { it.groupId == groupId && (includeArchived || !it.archived) }

    override fun lock(choreId: ChoreId) = find(choreId)

    override fun listResponsibilities(choreId: ChoreId) =
        responsibilities.filter { it.choreId == choreId }

    override fun listResponsibilitiesForPerson(groupId: GroupId, personId: PersonId) =
        responsibilities.filter { row ->
            row.personId == personId && chores.any { it.id == row.choreId && it.groupId == groupId }
        }

    override fun replaceResponsibilities(choreId: ChoreId, rows: List<ChoreResponsibility>) {
        responsibilities.removeAll { it.choreId == choreId }
        responsibilities += rows
    }

    override fun saveResponsibility(row: ChoreResponsibility) {
        responsibilities.removeAll { it.choreId == row.choreId && it.personId == row.personId }
        responsibilities += row
    }

    override fun setPersonActive(groupId: GroupId, personId: PersonId, active: Boolean): Int {
        var count = 0
        val updated = responsibilities.map { row ->
            val chore = find(row.choreId)
            val switched = if (active) row.paused else row.active
            if (chore?.groupId == groupId && row.personId == personId && switched) {
                count++
                row.copy(active = active, paused = !active)
            } else row
        }
        responsibilities.clear()
        responsibilities += updated
        return count
    }
}

class MockChoreEventRepository : ChoreEventRepository {
    val events = mutableListOf<ChoreEvent>()
    private var nextId = 1L

    override fun insert(event: ChoreEvent): ChoreEvent {
        if (event.isOpen && events.any { it.choreId == event.choreId && it.isOpen }) {
            error("one open event per chore")
        }
        val saved = event.copy(id = ChoreEventId(nextId++))
        events += saved
        return saved
    }

    override fun update(event: ChoreEvent): ChoreEvent {
        events.removeAll { it.id == event.id }
        events += event
        return event
    }

    override fun find(eventId: ChoreEventId) = events.find { it.id == eventId }

    override fun findOpen(choreId: ChoreId) = events.find { it.choreId == choreId && it.isOpen }

    override fun deleteOpen(choreId: ChoreId) {
        events.removeAll { it.choreId == choreId && it.isOpen }
    }

    override fun listOpen(groupId: GroupId) = events.filter { it.groupId == groupId && it.isOpen }

    override fun latestEventAt(choreId: ChoreId) =
        events.filter { it.choreId == choreId }.maxOfOrNull { it.assignedAt }

    override fun completionCount(choreId: ChoreId, personId: PersonId) =
        events.count { it.choreId == choreId && it.completedBy == personId && it.completedAt != null }

    override fun leaderboard(groupId: GroupId): List<ChoreLeaderboardEntry> {
        return emptyList()
    }
}

class MockGroupChoreSettingsRepository : GroupChoreSettingsRepository {
    private val byGroup = mutableMapOf<GroupId, GroupChoreSettings>()

    override fun find(groupId: GroupId) = byGroup[groupId]

    override fun getOrCreate(groupId: GroupId) =
        byGroup.getOrPut(groupId) { GroupChoreSettings(groupId) }

    override fun save(settings: GroupChoreSettings): GroupChoreSettings {
        byGroup[settings.groupId] = settings
        return settings
    }

    override fun listAll() = byGroup.values.toList()

    var skipLock: Boolean = false

    override fun lockForUpdateSkipLocked(groupId: GroupId) =
        if (skipLock) null else find(groupId)

    fun clear() {
        byGroup.clear()
    }
}

class MockTelegramIdentityRepository : TelegramIdentityRepository {
    val byUserId = mutableMapOf<Long, PersonId>()
    val byUsername = mutableMapOf<String, PersonId>()
    val codes = mutableMapOf<String, Pair<PersonId, Instant>>()

    override fun findByTelegramUserId(telegramUserId: Long) = byUserId[telegramUserId]

    override fun findByTelegramUsername(username: String) =
        byUsername[username.removePrefix("@")]

    override fun findTelegramUserId(personId: PersonId) =
        byUserId.entries.find { it.value == personId }?.key

    override fun link(personId: PersonId, telegramUserId: Long, telegramUsername: String?) {
        byUserId[telegramUserId] = personId
        if (telegramUsername != null) byUsername[telegramUsername.removePrefix("@")] = personId
    }

    override fun issueLinkCode(personId: PersonId, now: Instant): String {
        val code = "L${personId.value}"
        codes[code] = personId to now.plusSeconds(600)
        return code
    }

    override fun peekLinkCode(personId: PersonId, now: Instant) =
        codes.entries.find { it.value.first == personId && it.value.second.isAfter(now) }?.key

    override fun consumeLinkCode(code: String, now: Instant): PersonId? {
        val entry = codes.remove(code) ?: return null
        return if (entry.second.isAfter(now)) entry.first else null
    }

    fun clear() {
        byUserId.clear()
        byUsername.clear()
        codes.clear()
    }
}
