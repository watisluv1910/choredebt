package tk.vhhg.choredebt.rest

import org.springframework.boot.web.servlet.FilterRegistrationBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import tk.vhhg.choredebt.port.AuthRepository


@Configuration
class FilterConfig {
//    @Bean
//    fun registerJwtFilter(authRepo: AuthRepository): FilterRegistrationBean<JwtFilter> {
//        val registrationBean: FilterRegistrationBean<JwtFilter> = FilterRegistrationBean()
//
//        registrationBean.setFilter(JwtFilter(authRepo))
//        registrationBean.addUrlPatterns("/*")
//        registrationBean.order = 1
//
//        return registrationBean
//    }
}
