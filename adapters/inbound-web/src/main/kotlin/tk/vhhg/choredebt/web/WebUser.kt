package tk.vhhg.choredebt.web

import tk.vhhg.choredebt.model.PersonId

/**
 * Signed-in browser user attached to the request by [WebAuthInterceptor].
 *
 * Injected into controller methods by the [WebUser] argument resolver in
 * [WebMvcConfig].
 *
 * @param personId domain person id.
 * @param username login name extracted from the access token.
 */
data class WebUser(
    val personId: PersonId,
    val username: String,
)
