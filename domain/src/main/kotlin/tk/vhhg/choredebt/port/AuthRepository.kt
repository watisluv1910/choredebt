package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.AuthResult
import tk.vhhg.choredebt.model.PersonId

interface AuthRepository {
    fun login(username: String, password: String): AuthResult
    fun register(
        username: String,
        password: String,
        groupPassword: String?
    ): AuthResult

    fun restorePassword(username: String, newPassword: String, groupPassword: String): AuthResult

    fun refresh(refreshToken: String): Pair<String, String>?

    fun extractUsernameAndPersonId(token: String): Pair<String, PersonId>?

}