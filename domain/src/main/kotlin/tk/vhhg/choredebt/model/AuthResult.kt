package tk.vhhg.choredebt.model

sealed interface AuthResult {
    data object InvalidUsername : AuthResult
    data object UsernameTaken : AuthResult
    data object UsernameDoesNotExist : AuthResult
    data object PasswordIncorrect : AuthResult
    data object GroupCodeIncorrect : AuthResult
    data class Success(val tokens: Pair<String, String>) : AuthResult
}