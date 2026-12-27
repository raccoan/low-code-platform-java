package lowcode.com;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.http.HttpMethod;

// 认证配置：管理密码验证、登录/退出过滤器及认证接口的访问规则。
@Configuration
public class SecurityConfig {
    // 注册 BCrypt 密码处理器，框架用 matches 校验用户输入与数据库哈希。
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    // 创建安全过滤器链，在请求进入 Controller 前完成认证与访问检查。
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {

        // 选择认证、页面与历史 API 的安全过滤范围；HEAD 与对应 GET 使用相同的认证规则。
        // 匹配的写请求同时经过默认 CSRF 校验。
        http.securityMatchers(matchers -> matchers
                .requestMatchers("/api/auth/**", "/api/pages")
                .requestMatchers(HttpMethod.GET, "/api/pages/{id}")
                .requestMatchers(HttpMethod.HEAD, "/api/pages/{id}")
                .requestMatchers(HttpMethod.PUT, "/api/pages/{id}")
                .requestMatchers(HttpMethod.DELETE, "/api/pages/{id}")
                .requestMatchers(HttpMethod.PATCH, "/api/pages/{id}/name")
                .requestMatchers(HttpMethod.GET, "/api/versions/page/{pageId}")
                .requestMatchers(HttpMethod.HEAD, "/api/versions/page/{pageId}")
                .requestMatchers(HttpMethod.GET, "/api/versions/page/{pageId}/{version}")
                .requestMatchers(HttpMethod.HEAD, "/api/versions/page/{pageId}/{version}")
                .requestMatchers(HttpMethod.DELETE, "/api/versions/page/{pageId}")
                .requestMatchers(
                        HttpMethod.POST,
                        "/api/versions/page/{pageId}/{version}/restore"
                )
        );

        // 登录、注册和获取 CSRF Token 允许匿名访问；链内其他请求必须登录。

        http.authorizeHttpRequests(auth -> auth
                .requestMatchers(
                        "/api/auth/login",
                        "/api/auth/csrf",
                        "/api/auth/register"
                ).permitAll()
                .anyRequest().authenticated()
        );

        // 指定 POST 登录处理地址，框架读取表单、查询用户并验证密码。
        http.formLogin(form->form.loginProcessingUrl("/api/auth/login")
                .successHandler((request, response, authentication) -> {
                    response.setStatus(200);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"success\":true}");
                }).failureHandler((request, response, exception) -> {
                    response.setStatus(401);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"success\":false}");
                })

        );
        // 【新增】由 Security 处理退出请求，注销 Session 后返回成功 JSON。
        http.logout(logout -> logout.logoutUrl("/api/auth/logout")
                .logoutSuccessHandler((request, response, authentication) -> {
                    response.setStatus(200);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"success\":true}");
                }));



        // 未登录而访问受保护接口时返回 401，供 Vue 识别匿名状态。
        http.exceptionHandling(exception -> exception.authenticationEntryPoint((request, response, exception1) -> {
            response.setStatus(401);
        }));

        // 根据上述规则创建 Spring 管理的安全过滤器链，在 Controller 前检查请求。
        return http.build();
    }
}
