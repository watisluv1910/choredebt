package tk.vhhg.choredebt.web

import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import tk.vhhg.choredebt.model.PushSubscription
import tk.vhhg.choredebt.service.SubscribePushService
import tk.vhhg.choredebt.service.UnsubscribePushService

/**
 * Notifications on the current browser, called by `pwa.js`.
 *
 * Owns `POST /app/push/subscribe` and `POST /app/push/unsubscribe`.
 * Requires a valid session cookie (see [WebAuthInterceptor]).
 *
 */
@RestController
class PushController(
    private val subscribePushService: SubscribePushService,
    private val unsubscribePushService: UnsubscribePushService,
) {
    /**
     * Send notifications of the signed-in user to this browser.
     *
     * Serves `POST /app/push/subscribe`.
     *
     * @param user current browser user.
     * @param endpoint address of the browser at its push service.
     * @param p256dh public key of the browser.
     * @param auth secret of the browser.
     * @param confirm `false` when the page repeats a subscription made earlier.
     *
     * @return `204`, or `400` when the push service or the keys are not accepted.
     */
    @PostMapping("/app/push/subscribe")
    fun subscribe(
        user: WebUser,
        @RequestParam endpoint: String,
        @RequestParam p256dh: String,
        @RequestParam auth: String,
        @RequestParam confirm: Boolean,
    ): ResponseEntity<Unit> {
        val accepted = subscribePushService(PushSubscription(user.personId, endpoint, p256dh, auth), confirm)
        return if (accepted) ResponseEntity.noContent().build() else ResponseEntity.badRequest().build()
    }

    /**
     * Stop sending notifications to this browser.
     *
     * Serves `POST /app/push/unsubscribe`.
     *
     * @param user current browser user.
     * @param endpoint address of the browser at its push service.
     *
     * @return `204`.
     */
    @PostMapping("/app/push/unsubscribe")
    fun unsubscribe(user: WebUser, @RequestParam endpoint: String): ResponseEntity<Unit> {
        unsubscribePushService(user.personId, endpoint)
        return ResponseEntity.noContent().build()
    }
}
