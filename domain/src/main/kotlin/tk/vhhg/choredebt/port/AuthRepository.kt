package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.PersonId

interface AuthRepository {
    fun login(username: String, password: String): Pair<String, String>?
    fun register(
        username: String,
        password: String,
        groupPassword: String?
    ): Pair<String, String>?

    fun refresh(refreshToken: String): Pair<String, String>?

    fun extractUsernameAndPersonId(token: String): Pair<String, PersonId>?

}