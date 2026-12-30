package tk.vhhg.choredebt.web

import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Configuration
import org.springframework.web.method.support.HandlerMethodArgumentResolver
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer
import org.springframework.core.MethodParameter
import org.springframework.web.bind.support.WebDataBinderFactory
import org.springframework.web.context.request.NativeWebRequest
import org.springframework.web.method.support.ModelAndViewContainer
import jakarta.servlet.http.HttpServletRequest

/**
 * MVC wiring for the browser adapter.
 *
 * Enables [WebProperties] and registers [WebAuthInterceptor] plus a
 * [WebUser] method-argument resolver that reads
 * [WebAuthSupport.USER_ATTR] from the request.
 *
 */
@Configuration
@EnableConfigurationProperties(WebProperties::class)
class WebMvcConfig(
    private val interceptor: WebAuthInterceptor,
) : WebMvcConfigurer {
    /**
     * Apply [WebAuthInterceptor] to auth routes, invitations, and the `/app` prefix.
     *
     * Path patterns: `/`, `/login`, `/login/callback`, `/register`,
     * `/logout`, and every path under `/invite` and `/app`.
     *
     * @param registry Spring interceptor registry.
     */
    override fun addInterceptors(registry: InterceptorRegistry) {
        registry.addInterceptor(interceptor)
            .addPathPatterns("/", "/login/**", "/register", "/logout", "/invite/**", "/app/**")
    }

    /**
     * Resolve [WebUser] controller parameters from the interceptor attribute.
     *
     * Parameters of type [WebUser] receive
     * [WebAuthSupport.USER_ATTR], which may be `null` on public pages.
     *
     * @param resolvers list to append to.
     */
    override fun addArgumentResolvers(resolvers: MutableList<HandlerMethodArgumentResolver>) {
        resolvers += object : HandlerMethodArgumentResolver {
            override fun supportsParameter(parameter: MethodParameter) =
                parameter.parameterType == WebUser::class.java

            override fun resolveArgument(
                parameter: MethodParameter,
                mavContainer: ModelAndViewContainer?,
                webRequest: NativeWebRequest,
                binderFactory: WebDataBinderFactory?,
            ): Any? {
                val request = webRequest.getNativeRequest(HttpServletRequest::class.java)
                return request?.getAttribute(WebAuthSupport.USER_ATTR)
            }
        }
    }
}
