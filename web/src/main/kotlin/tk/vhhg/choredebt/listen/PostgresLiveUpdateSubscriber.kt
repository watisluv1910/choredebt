package tk.vhhg.choredebt.listen

import org.postgresql.jdbc.PgConnection
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.SmartLifecycle
import org.springframework.stereotype.Component
import tk.vhhg.choredebt.live.LiveUpdateMessage
import tk.vhhg.choredebt.log.AppMarkers
import io.github.oshai.kotlinlogging.KotlinLogging
import java.sql.Connection
import java.sql.DriverManager
import kotlin.concurrent.thread

/**
 * Dedicated Postgres LISTEN loop for [LiveUpdateMessage.CHANNEL].
 *
 * Uses a DriverManager connection that is never returned to Hikari.
 * A payload that fails to render is logged and skipped, so one broken card
 * does not drop the connection and the notifications behind it.
 * Present only on the web classpath.
 */
@Component
class PostgresLiveUpdateSubscriber(
    @Value($$"${spring.datasource.url}") private val jdbcUrl: String,
    @Value($$"${spring.datasource.username}") private val username: String,
    @Value($$"${spring.datasource.password:}") private val password: String,
    private val handler: SseLiveUpdateHandler
) : SmartLifecycle {

    private val log = KotlinLogging.logger {}

    @Volatile
    private var running = false
    private var worker: Thread? = null

    @Volatile
    private var listenConnection: Connection? = null

    override fun start() {
        if (running) return
        running = true
        worker = thread(name = "pg-listen-choredebt-live", isDaemon = true) { listenLoop() }
        log.info(AppMarkers.LIVE) { "listen started channel=${LiveUpdateMessage.CHANNEL}" }
    }

    override fun stop() {
        running = false
        listenConnection?.runCatching { close() }
        listenConnection = null
        worker?.interrupt()
        worker = null
    }

    override fun isRunning(): Boolean = running

    override fun isAutoStartup(): Boolean = true

    override fun getPhase(): Int = Int.MAX_VALUE

    private fun listenLoop() {
        Class.forName("org.postgresql.Driver")
        while (running) {
            try {
                DriverManager.getConnection(jdbcUrl, username, password).use { connection ->
                    listenConnection = connection
                    connection.autoCommit = true
                    connection.createStatement().use { stmt ->
                        stmt.execute("LISTEN ${LiveUpdateMessage.CHANNEL}")
                    }
                    val pg = connection.unwrap(PgConnection::class.java)
                    while (running) {
                        val notifications = pg.getNotifications(5_000) ?: continue
                        for (notification in notifications) {
                            val payload = notification.parameter ?: continue
                            val message = LiveUpdateMessage.decode(payload) ?: continue
                            runCatching { handler.handle(message) }.onFailure { error ->
                                log.warn(AppMarkers.LIVE, error) { "live update failed payload=$payload" }
                            }
                        }
                    }
                }
            } catch (error: Exception) {
                if (running) {
                    log.warn(AppMarkers.LIVE, error) { "listen loop failed; retrying" }
                    Thread.sleep(1_000)
                }
            } finally {
                listenConnection = null
            }
        }
    }
}
