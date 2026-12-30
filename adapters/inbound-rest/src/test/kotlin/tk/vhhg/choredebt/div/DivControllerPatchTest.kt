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
import tk.vhhg.choredebt.service.GetGroupPasswordService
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
            getGroupPasswordService = GetGroupPasswordService(personRepo),
            getThemesService = GetThemesService(object : ThemeRepository {
                override fun findAll(): List<Theme> = emptyList()
            }),
        )
        return DivController(
            authRepository = auth,
            sseHub = SseHub(),
            cardsFactory = factory,
        )
    }

    @Test
    fun restoreSuccessReturnsSetTokensPatch() {
        val auth = RecordingPatchAuthRepository(
            restoreResult = AuthResult.Success("access-1" to "refresh-1"),
        )
        val json = controller(auth).patch(null, "lr/lr/s/username/alice/password/secret/grp/CODE1", "1.0")
        val root = mapper.readTree(json)
        val actions = root.path("patch").path("on_applied_actions")
        assertTrue(actions.isArray && actions.size() > 0)
        val url = actions[0].path("url").asString()
        assertTrue(url.contains("choredebt://set-tokens"))
        assertTrue(url.contains("access=access-1"))
        assertTrue(url.contains("refresh=refresh-1"))
        assertEquals(RecordingPatchAuthRepository.Op.RESTORE, auth.lastOp)
    }

    @Test
    fun restoreBadCodeReturnsNotifyPatch() {
        val auth = RecordingPatchAuthRepository(restoreResult = AuthResult.GroupCodeIncorrect)
        val json = controller(auth).patch(null, "lr/lr/s/username/alice/password/secret/grp/BAD", "1.0")
        val url = mapper.readTree(json).path("patch").path("on_applied_actions")[0].path("url").asString()
        assertTrue(url.contains("choredebt://notify"))
        assertTrue(url.contains(Res.group_code_incorrect_auth.ru))
    }

    @Test
    fun invalidUsernameReturnsNotifyPatch() {
        val auth = RecordingPatchAuthRepository(registerResult = AuthResult.InvalidUsername)
        val json = controller(auth).patch(null, "lr/lr/r/username/-bad/password/secret/grp/JOIN1", "1.0")
        val url = mapper.readTree(json).path("patch").path("on_applied_actions")[0].path("url").asString()
        assertTrue(url.contains("choredebt://notify"))
        assertTrue(url.contains(Res.invalid_username.ru))
    }

    @Test
    fun restoreRequiresGroupCode() {
        val auth = RecordingPatchAuthRepository()
        val ex = assertFailsWith<ResponseStatusException> {
            controller(auth).patch(null, "lr/lr/s/username/alice/password/secret/grp/", "1.0")
        }
        assertEquals(HttpStatus.BAD_REQUEST, ex.statusCode)
        assertEquals("null grp", ex.reason)
        assertEquals(null, auth.lastOp)
    }

    @Test
    fun registerStillUsesRegisterPath() {
        val auth = RecordingPatchAuthRepository(
            registerResult = AuthResult.Success("a" to "r"),
        )
        controller(auth).patch(null, "lr/lr/r/username/newbie/password/secret/grp/JOIN1", "1.0")
        assertEquals(RecordingPatchAuthRepository.Op.REGISTER, auth.lastOp)
    }

    @Test
    fun loginStillUsesLoginPath() {
        val auth = RecordingPatchAuthRepository(
            loginResult = AuthResult.Success("a" to "r"),
        )
        controller(auth).patch(null, "lr/lr/l/username/alice/password/secret", "1.0")
        assertEquals(RecordingPatchAuthRepository.Op.LOGIN, auth.lastOp)
    }
}

private class RecordingPatchAuthRepository(
    var loginResult: AuthResult = AuthResult.PasswordIncorrect,
    var registerResult: AuthResult = AuthResult.UsernameTaken,
    var restoreResult: AuthResult = AuthResult.GroupCodeIncorrect,
) : AuthRepository {

    enum class Op { LOGIN, REGISTER, RESTORE }

    var lastOp: Op? = null

    override fun login(username: String, password: String): AuthResult {
        lastOp = Op.LOGIN
        return loginResult
    }

    override fun register(username: String, password: String, groupPassword: String?): AuthResult {
        lastOp = Op.REGISTER
        return registerResult
    }

    override fun restorePassword(username: String, newPassword: String, groupPassword: String): AuthResult {
        lastOp = Op.RESTORE
        return restoreResult
    }

    override fun refresh(refreshToken: String): Pair<String, String>? = error("not used")

    override fun extractUsernameAndPersonId(token: String): Pair<String, PersonId>? = error("not used")
}

private class PatchPersonRepository : PersonRepository {
    override fun getPeopleInGroup(groupId: GroupId): List<Person> = emptyList()
    override fun get(personId: PersonId): Person? = null
    override fun add(person: Person, passwordHash: String): PersonId = error("not used")
    override fun getGroupPassword(personId: PersonId): String? = null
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
