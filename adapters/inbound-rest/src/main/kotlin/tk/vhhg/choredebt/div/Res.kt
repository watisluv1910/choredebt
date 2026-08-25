package tk.vhhg.choredebt.div

object Res {
    val password_incorrect = Translation("Неверный пароль", "Password incorrect")
    val registration_generic_error = Translation("Имя пользователя занято или введён неверный код", "Username taken or group code incorrect")
    val forgot_password = Translation("Забыли пароль? Восстановить", "Forgot password? Restore")
    val passwords_do_not_match = Translation("Пароли%20не%20совпадают", "Passwords%20do%20not%match")
    val new_password = Translation("Новый пароль", "New password")
    val password_restoration = Translation("Восстановление пароля", "Restore password")
    val how_much = Translation("сколько", "amount")
    val reason = Translation("за что", "reason")
    val split = Translation("Разделить", "Split")
    val each = Translation("С каждого", "Each")
    val no_debts = Translation("Долгов нет", "There are no debts")
    val submit = Translation("Готово", "Submit")
    val logout = Translation("Выйти", "Log out")
    val theme = Translation("Темы", "Themes")
    val group_code_on_profile = Translation("Код группы: ", "Group code: ")
    val your_username = Translation("Ваше имя пользователя", "Your username")
    val my_friends_already_use = Translation("Мои друзья уже пользуются приложением", "My friends already use this app")
    val log_in = Translation("Войти", "Log in")
    val dont_have_an_account = Translation("Нет аккаунта? Зарегистрироваться", "Don't have an account? Register")
    val login = Translation("Вход", "Log in")
    val already_have_an_account = Translation("Уже есть аккаунт? Войти", "Already have an account? Log in")
    val register = Translation("Зарегистрироваться", "Register")
    val group_code = Translation("Код группы", "Group code")
    val confirm_password = Translation("Повторите пароль", "Confirm password")
    val password = Translation("Пароль", "password")
    val username = Translation("Имя пользователя", "Username")
    val registration = Translation("Регистрация", "Register")
}
data class Translation(
    val ru: String,
    val en: String,
) {
    operator fun get(code: String): String? {
        return when (code) {
            "ru" -> ru
            "en" -> en
            else -> null
        }
    }
}
