package tk.vhhg.choredebt.web

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import tk.vhhg.choredebt.log.LogContext

/**
 * Clears SLF4J MDC person/group keys after every HTTP request, including Div/REST.
 */
@Component
class LogContextCleanupFilter : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        try {
            filterChain.doFilter(request, response)
        } finally {
            LogContext.clear()
        }
    }
}
