//package tk.vhhg.choredebt.rest
//
//import jakarta.servlet.FilterChain
//import jakarta.servlet.http.HttpServletRequest
//import jakarta.servlet.http.HttpServletResponse
//import org.springframework.stereotype.Component
//import org.springframework.util.AntPathMatcher
//import org.springframework.web.filter.OncePerRequestFilter
//import tk.vhhg.choredebt.port.AuthRepository
//
//@Component
//class JwtFilter(
//    private val authRepository: AuthRepository,
//) : OncePerRequestFilter() {
//
//    override fun shouldNotFilter(request: HttpServletRequest): Boolean {
//        val path = request.servletPath
//        return AntPathMatcher().match("/auth/**", path)
//    }
//
//    override fun doFilterInternal(
//        request: HttpServletRequest,
//        response: HttpServletResponse,
//        filterChain: FilterChain
//    ) {
//        try {
//            val authHeader = request.getHeader("Authorization")
//            if (authHeader == null || !authHeader.startsWith("Bearer ")) {
//                response.status = HttpServletResponse.SC_UNAUTHORIZED
//                response.writer.write("Invalid JWT token 1")
//                return
//            }
//            val token = authHeader.substring(7)
//            val userInfo = authRepository.extractUsernameAndPersonId(token)
//            if (userInfo == null) {
//                response.status = HttpServletResponse.SC_UNAUTHORIZED
//                response.writer.write("Invalid JWT token 2")
//                return
//            }
//            val (username, personId) = userInfo
//            request.setAttribute("username", username)
//            request.setAttribute("personId", personId)
//            filterChain.doFilter(request, response)
//        } catch (e: Exception) {
//            response.status = HttpServletResponse.SC_UNAUTHORIZED
//            response.writer.write("Error processing JWT token: ${e.message}")
//        }
//    }
//}
