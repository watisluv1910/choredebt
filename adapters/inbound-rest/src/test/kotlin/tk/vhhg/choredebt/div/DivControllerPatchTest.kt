package tk.vhhg.choredebt.div

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import tk.vhhg.choredebt.div.sse.SseHub
import tk.vhhg.choredebt.model.AuthResult
import tk.vhhg.choredebt.model.Balance
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.HistoryPage
import tk.vhhg.choredebt.model.OperationType
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.Theme
import tk.vhhg.choredebt.port.AuthRepository
import tk.vhhg.choredebt.port.DebtRepository
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.port.ThemeRepository
import tk.vhhg.choredebt.service.AppProperties
import tk.vhhg.choredebt.service.GetGroupService
import tk.vhhg.choredebt.service.GetThemesService
import tk.vhhg.choredebt.service.debt.GetBalanceService
import tk.vhhg.choredebt.service.debt.GetHistoryTransactionService
import tk.vhhg.choredebt.service.debt.GetLatestHistoryTransactionService
import tools.jackson.databind.json.JsonMapper
import java.time.Instant

class DivControllerPatchTest {

    private val mapper = JsonMapper.builder().build()

    private fun controller(auth: AuthRepository): DivController {
        val personRepo = PatchPersonRepository()
        val debtRepo = PatchDebtRepository()
        val factory = DebtsCardFactory(
            getBalanceService = GetBalanceService(debtRepo, personRepo),
            getGroupService = GetGroupService(personRepo),
            getLatestHistoryTransactionService = GetLatestHistoryTransactionService(debtRepo),
            getHistoryTransactionService = GetHistoryTransactionService(debtRepo),
            issueGroupInvitationService = fakeInvitations(personRepo),
            getThemesService = GetThemesService(object : ThemeRepository {
                override fun findAll(): List<Theme> = emptyList()
            }),
            appProperties = AppProperties(),
        )
        return DivController(
            authRepository = auth,
            sseHub = SseHub(),
            cardsFactory = factory,
        )
    }

    @Test
    fun loginSuccessReturnsSetTokensPatch() {
        val auth = RecordingPatchAuthRepository(
            loginResult = AuthResult.Success("access-1" to "refresh-1"),
        )
        val json = controller(auth).patch(null, "lr/lr/l/username/alice/password/secret", "1.0")
        val root = mapper.readTree(json)
        val actions = root.path("patch").path("on_applied_actions")
        assertTrue(actions.isArray && actions.size() > 0)
        val url = actions[0].path("url").asString()
        assertTrue(url.contains("choredebt://set-tokens"))
        assertTrue(url.contains("access=access-1"))
        assertTrue(url.contains("refresh=refresh-1"))
        assertEquals("login alice secret", auth.lastCall)
    }

    @Test
    fun restoreMailsLetterAndNeedsNoCode() {
        val auth = RecordingPatchAuthRepository()
        val json = controller(auth).patch(null, "lr/lr/s/username/alice", "1.0")
        assertEquals("choredebt://notify?message=${Res.password_reset_sent.ru}", notifyUrl(json))
        assertEquals("reset alice", auth.lastCall)
    }

    @Test
    fun failuresAreExplained() {
        val messages = mapOf(
            AuthResult.InvalidUsername to Res.invalid_username.ru,
            AuthResult.UsernameTaken to Res.username_taken.ru,
            AuthResult.PasswordTooWeak to Res.password_too_weak.ru,
            AuthResult.Unavailable to Res.login_unavailable.ru,
        )
        for ((result, message) in messages) {
            val json = controller(RecordingPatchAuthRepository(registerResult = result))
                .patch(null, "lr/lr/r/username/bob/password/secret", "1.0")
            assertEquals("choredebt://notify?message=$message", notifyUrl(json))
        }
    }

    @Test
    fun registerStillUsesRegisterPath() {
        val auth = RecordingPatchAuthRepository(
            registerResult = AuthResult.Success("a" to "r"),
        )
        controller(auth).patch(null, "lr/lr/r/username/newbie/password/secret", "1.0")
        assertEquals("register newbie secret", auth.lastCall)
    }

    @Test
    fun valuesThatLookLikeKeysStayValues() {
        val auth = RecordingPatchAuthRepository()
        controller(auth).patch(null, "lr/lr/l/username/password/password/username", "1.0")
        assertEquals("login password username", auth.lastCall)
    }

    @Test
    fun passwordIsRequired() {
        val auth = RecordingPatchAuthRepository()
        val ex = assertFailsWith<ResponseStatusException> {
            controller(auth).patch(null, "lr/lr/l/username/alice", "1.0")
        }
        assertEquals(HttpStatus.BAD_REQUEST, ex.statusCode)
        assertEquals("null password", ex.reason)
        assertEquals(null, auth.lastCall)
    }

    @Test
    fun authCardAsksForNoCode() {
        val json = controller(RecordingPatchAuthRepository()).authDiv("1.0")
        assertTrue(json.contains("lr/lr/r/username/"), json)
        assertTrue(json.contains("lr/lr/s/username/"), json)
        assertTrue(!json.contains("grp"), json)
    }

    private fun notifyUrl(json: String): String =
        mapper.readTree(json).path("patch").path("on_applied_actions")[0].path("url").asString()
}

private class RecordingPatchAuthRepository(
    private val loginResult: AuthResult = AuthResult.PasswordIncorrect,
    private val registerResult: AuthResult = AuthResult.UsernameTaken,
) : AuthRepository {

    var lastCall: String? = null

    override fun login(username: String, password: String): AuthResult {
        lastCall = "login $username $password"
        return loginResult
    }

    override fun register(username: String, password: String): AuthResult {
        lastCall = "register $username $password"
        return registerResult
    }

    override fun requestPasswordReset(username: String) {
        lastCall = "reset $username"
    }

    override fun refresh(refreshToken: String): AuthResult = error("not used")

    override fun logout(refreshToken: String) = error("not used")

    override fun extractUsernameAndPersonId(token: String): Pair<String, PersonId>? = error("not used")
}

private class PatchPersonRepository : PersonRepository {
    override fun getPeopleInGroup(groupId: GroupId): List<Person> = emptyList()
    override fun get(personId: PersonId): Person? = null
    override fun add(person: Person): PersonId = error("not used")
}

private class PatchDebtRepository : DebtRepository {
    override fun getHistoryAtAndAfter(afterDate: Instant, groupId: GroupId): List<DebtOperation> =
        emptyList()

    override fun getHistoryPage(groupId: GroupId, cursor: Long?, limit: Int): HistoryPage =
        HistoryPage(emptyList(), null)

    override fun getGroupBalance(personId: PersonId, groupId: GroupId): List<Balance> = emptyList()

    override fun addDebt(
        personId: PersonId,
        obligorId: PersonId,
        amount: Long,
        reason: String,
        type: OperationType,
        txId: Long,
        groupId: GroupId,
        createdAt: Instant,
        hasCorrespondingDebt: Boolean,
        createdBy: PersonId?,
    ): DebtOperation? = null

    override fun getNextTransactionId(groupId: GroupId): Long = 0

    override fun getLastTransactionId(groupId: GroupId): Long = 0

    override fun getLastTransaction(groupId: GroupId): List<DebtOperation> = emptyList()

    override fun getTransaction(groupId: GroupId, transactionId: Long): List<DebtOperation> = emptyList()

    override fun removeTransaction(transactionId: Long, groupId: GroupId) = Unit
}
