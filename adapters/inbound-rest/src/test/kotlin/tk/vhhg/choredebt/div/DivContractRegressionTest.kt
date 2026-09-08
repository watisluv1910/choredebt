package tk.vhhg.choredebt.div

import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import tk.vhhg.choredebt.rest.AuthController
import kotlin.test.Test
import kotlin.test.assertTrue

class DivContractRegressionTest {
    @Test
    fun authRoutesStayOnAuthPrefix() {
        val mapping = AuthController::class.java.getAnnotation(RequestMapping::class.java)
        assertTrue(mapping.value.contains("/auth"))
        val posts = AuthController::class.java.methods.mapNotNull { it.getAnnotation(PostMapping::class.java) }
            .flatMap { it.value.toList() + it.path.toList() }
        assertTrue(posts.contains("/login"))
        assertTrue(posts.contains("/register"))
        assertTrue(posts.contains("/restore"))
        assertTrue(posts.contains("/refresh"))
    }

    @Test
    fun divKitRoutesStayStable() {
        val methods = DivController::class.java.methods
        assertTrue(methods.any { it.getAnnotation(GetMapping::class.java)?.let { a -> "/div/auth" in a.value || "/div/auth" in a.path } == true })
        assertTrue(methods.any { it.getAnnotation(GetMapping::class.java)?.let { a -> "/div/sse" in a.path || "/div/sse" in a.value } == true })
        assertTrue(methods.any { it.getAnnotation(PatchMapping::class.java)?.let { a -> "/div" in a.value || "/div" in a.path } == true })
        val debts = DebtsDivController::class.java.methods
        assertTrue(debts.any { it.getAnnotation(GetMapping::class.java)?.let { a -> "/div/history" in a.value || "/div/history" in a.path } == true })
        assertTrue(debts.any { it.getAnnotation(PostMapping::class.java)?.let { a -> "/div/command" in a.value || "/div/command" in a.path } == true })
    }
}
