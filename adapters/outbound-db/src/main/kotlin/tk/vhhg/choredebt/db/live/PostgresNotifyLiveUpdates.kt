package tk.vhhg.choredebt.db.live

import org.springframework.jdbc.core.ConnectionCallback
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import tk.vhhg.choredebt.live.LiveUpdateMessage
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.port.GroupChoresChangedPort
import tk.vhhg.choredebt.port.GroupDebtsChangedPort
import tk.vhhg.choredebt.port.GroupMembersChangedPort
import io.github.oshai.kotlinlogging.KotlinLogging
import tk.vhhg.choredebt.log.AppMarkers

/**
 * Publishes live-update payloads on Postgres `NOTIFY choredebt_live`.
 *
 * Application services already invoke the ports after commit, so this
 * runs on a committed session. Both web and worker include this bean.
 */
@Component
class PostgresNotifyLiveUpdates(
    private val jdbcTemplate: JdbcTemplate,
) : GroupDebtsChangedPort, GroupChoresChangedPort, GroupMembersChangedPort {

    private val log = KotlinLogging.logger {}

    override fun onGroupDebtsChanged(groupId: GroupId) {
        notify(LiveUpdateMessage(LiveUpdateMessage.Kind.DEBTS, groupId))
    }

    override fun onGroupChoresChanged(groupId: GroupId) {
        notify(LiveUpdateMessage(LiveUpdateMessage.Kind.CHORES, groupId))
    }

    override fun onGroupMembersChanged(groupId: GroupId, refreshSplitter: Boolean) {
        notify(LiveUpdateMessage(LiveUpdateMessage.Kind.MEMBERS, groupId, refreshSplitter))
    }

    private fun notify(message: LiveUpdateMessage) {
        jdbcTemplate.execute(ConnectionCallback { connection ->
            connection.prepareStatement("SELECT pg_notify(?, ?)").use { statement ->
                statement.setString(1, LiveUpdateMessage.CHANNEL)
                statement.setString(2, message.encode())
                statement.execute()
            }
        })

        log.debug(AppMarkers.LIVE) {
            "notify ${message.kind} group=${message.groupId.value} refresh=${message.refreshSplitter}"
        }
    }
}
