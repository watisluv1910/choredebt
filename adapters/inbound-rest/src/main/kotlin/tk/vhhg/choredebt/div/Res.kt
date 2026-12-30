package tk.vhhg.choredebt.div

/**
 * Russian / English UI copy for DivKit cards.
 *
 * Some values are percent-encoded for `choredebt://notify?message=` query strings.
 */
object Res {
    val try_later_or_update = Translation("Попробуйте позже или обновите приложение", "Try later or update the app")
    val error = Translation("Ошибка", "Error")
    val retry = Translation("Попробовать снова", "Retry")
    val no_operations_created_yet = Translation("Ни одной операции не проведено", "No operations created yet")
    val fields_can_not_be_empty = Translation("Поля%20не%20могут%20быть%20пустыми", "Fields%20may%20not%20be%20empty")
    val password_can_not_be_empty = Translation("Пароль%20не%20может%20быть%20пустым", "Password%20may%20not%20be%20empty")
    val username_taken = Translation("Имя%20пользователя%20занято", "Username%20is%20taken")
    val invalid_username = Translation(
        "Имя%20пользователя%20содержит%20запрещённые%20символы",
        "Username%20contains%20illegal%20characters",
    )
    val password_incorrect = Translation("Неверное%20имя%20пользователя%20или%20пароль", "Incorrect%20username%20or%20password")
    val password_too_weak = Translation("Слишком%20простой%20пароль", "Password%20is%20too%20weak")
    val account_restricted = Translation(
        "Войдите%20через%20браузер,%20чтобы%20завершить%20настройку%20аккаунта",
        "Sign%20in%20with%20a%20browser%20to%20finish%20account%20setup",
    )
    val login_unavailable = Translation(
        "Сервис%20входа%20недоступен,%20попробуйте%20позже",
        "Login%20is%20unavailable,%20try%20later",
    )
    val password_reset_sent = Translation(
        "Если%20к%20аккаунту%20привязана%20почта,%20письмо%20уже%20отправлено",
        "If%20the%20account%20has%20an%20email,%20the%20letter%20is%20on%20its%20way",
    )
    val forgot_password = Translation("Забыли пароль? Восстановить", "Forgot password? Restore")
    val passwords_do_not_match = Translation("Пароли%20не%20совпадают", "Passwords%20do%20not%20match")
    val send_reset_letter = Translation("Отправить письмо", "Send the letter")
    val password_restoration = Translation("Восстановление пароля", "Restore password")
    val how_much = Translation("сколько", "amount")
    val reason = Translation("за что", "reason")
    val split = Translation("Разделить", "Split")
    val each = Translation("С каждого", "Each")
    val no_debts = Translation("Долгов нет", "There are no debts")
    val copied_to_clipboard = Translation("Скопировано%20в%20буфер%20обмена", "Copied%20to%20clipboard")
    val submit = Translation("Готово", "Submit")
    val logout = Translation("Выйти", "Log out")
    val theme = Translation("Темы", "Themes")
    val invitation_link = Translation("Ссылка-приглашение в группу", "Group invitation link")
    val your_username = Translation("Ваше имя пользователя", "Your username")
    val log_in = Translation("Войти", "Log in")
    val dont_have_an_account = Translation("Нет аккаунта? Зарегистрироваться", "Don't have an account? Register")
    val login = Translation("Вход", "Log in")
    val already_have_an_account = Translation("Уже есть аккаунт? Войти", "Already have an account? Log in")
    val register = Translation("Зарегистрироваться", "Register")
    val confirm_password = Translation("Повторите пароль", "Confirm password")
    val password = Translation("Пароль", "password")
    val username = Translation("Имя пользователя", "Username")
    val registration = Translation("Регистрация", "Register")
}
/**
 * One localized string pair used by [Res].
 *
 * @param ru Russian text
 * @param en English text
 */
data class Translation(
    val ru: String,
    val en: String,
) {
    /**
     * Looks up a locale code.
     *
     * @param code `ru` or `en`
     *
     * @return the matching string, or `null` for any other code
     */
    operator fun get(code: String): String? {
        return when (code) {
            "ru" -> ru
            "en" -> en
            else -> null
        }
    }
}
