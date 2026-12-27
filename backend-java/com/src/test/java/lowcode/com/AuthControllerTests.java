package lowcode.com;

import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import tools.jackson.databind.json.JsonMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import({
        SecurityConfig.class,
        LoginUserService.class,
        RegistrationService.class,
        AuthController.class
})

// 验收真实认证过滤器、Service 和 Controller，仅以测试 Mapper 替代 MySQL，避免修改实际用户表。
@SpringJUnitConfig(AuthControllerTests.TestConfig.class)
@WebAppConfiguration
class AuthControllerTests {
    @Autowired
    private WebApplicationContext context;
    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter securityFilter;
    private MockMvc mvc;

    @BeforeEach
    // 创建经过安全过滤器的模拟 MVC 请求入口。
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilter).build();
    }

    @Test
    // 验证登录失败、登录成功、Session 恢复身份以及退出。
    void authenticatesUserAndRestoresIdentityFromSession() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        MockHttpSession session = new MockHttpSession();
        Csrf csrf = getCsrf(session);
        // 测试错误密码和缺少 CSRF 的请求均无法建立身份。
        mvc.perform(post("/api/auth/login").session(session)
                        .param("username", "alice").param("password", "wrong")
                        .header(csrf.headerName(), csrf.token()))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").session(session)
                        .param("username", "alice").param("password", "test123456"))
                .andExpect(status().isForbidden());

        csrf = getCsrf(session);
        var login = mvc.perform(post("/api/auth/login").session(session)
                        .param("username", "alice").param("password", "test123456")
                        .header(csrf.headerName(), csrf.token()))
                .andExpect(status().isOk()).andReturn();
        session = (MockHttpSession) login.getRequest().getSession(false);

        // 独立请求通过 Session 恢复认证对象，Controller 返回数据库用户 ID。
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.username").value("alice"));

        csrf = getCsrf(session);
        mvc.perform(post("/api/auth/logout").session(session)
                        .header(csrf.headerName(), csrf.token()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    // 检查历史路由是否进入安全过滤器链，防止路径拼写错误造成认证遗漏。
    @Test
    void protectsHistoryRoutes() throws Exception {
        String history = "/api/versions/page/page-1";
        mvc.perform(get(history)).andExpect(status().isUnauthorized());
        mvc.perform(get(history + "/1")).andExpect(status().isUnauthorized());
        mvc.perform(head(history)).andExpect(status().isUnauthorized());
        mvc.perform(head(history + "/1")).andExpect(status().isUnauthorized());
        mvc.perform(delete(history)).andExpect(status().isForbidden());

        // 即使匿名请求拿到了合法 CSRF Token，也必须先登录。
        MockHttpSession session = new MockHttpSession();
        Csrf csrf = getCsrf(session);
        mvc.perform(delete(history).session(session)
                        .header(csrf.headerName(), csrf.token()))
                .andExpect(status().isUnauthorized());
    }

    // 模拟浏览器从 CSRF 接口取 Token 和请求头名称。
    private Csrf getCsrf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/csrf").session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var json = new JsonMapper().readTree(body);
        return new Csrf(json.get("headerName").asText(), json.get("token").asText());
    }

    private record Csrf(String headerName, String token) {}

    @TestConfiguration
    @EnableWebMvc
    @EnableWebSecurity
    @Import({SecurityConfig.class, LoginUserService.class, AuthController.class})
    static class TestConfig {
        @Bean
        // 用固定测试用户替代数据库访问，仍使用真实密码编码器。
        UserMapper userMapper(PasswordEncoder encoder) {
            String hash = encoder.encode("test123456");
            return new UserMapper() {

                @Override
                public UserRow findByUsername(String username) {
                    return "alice".equals(username)
                            ? new UserRow(1L, "alice", hash)
                            : null;
                }

                @Override
                public int insertUser(String username, String passwordHash) {
                    return 1;
                }
            };
        }
    }
}
