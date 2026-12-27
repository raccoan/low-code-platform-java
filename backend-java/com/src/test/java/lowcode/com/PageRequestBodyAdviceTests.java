package lowcode.com;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;

// 验证请求体大小限制在临界值附近的行为。
class PageRequestBodyAdviceTests {

    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private int createCalls;

    // 测试用的 Service。接收 Controller 传来的新建请求，记录调用并返回临时页面。
    private final PageService pageService = new PageService(null, null, event -> {}) {
        @Override
        public PageDetail createPage(PageCreateRequest request,Long ownerId) {
            createCalls++;
            return new PageDetail("test-id", request.name(), "", "", "", 1, request.schema());
        }
    };

    // 让模拟请求经过项目里的 Controller 和请求体检查。
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new PageController(pageService))
            .setControllerAdvice(new PageRequestBodyAdvice())
            .setCustomArgumentResolvers(
                    new AuthenticationPrincipalArgumentResolver()
            )
            .build();

    @BeforeEach
    // 在每次测试前设置模拟登录用户，供 Controller 读取认证身份。
    void loginTestUser() {
        LoginUser user = new LoginUser(1L, "alice", "test-hash");

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        user, null, user.getAuthorities()
                )
        );
    }

    @AfterEach
    // 清理线程中的认证信息，避免影响后续用例。
    void clearTestUser() {
        SecurityContextHolder.clearContext();
    }

    @Test
    // 恰好达到大小上限的请求应进入业务处理。
    void acceptsBodyAtLimit() throws Exception {
        mvc.perform(post("/api/pages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyWithSize(MAX_BYTES)))
                .andExpect(status().isCreated());

        assertEquals(1, createCalls);
    }

    @Test
    // 超出上限一个字节应返回 413，并且不能调用业务层。
    void rejectsBodyOneByteOverLimit() throws Exception {
        var response = mvc.perform(post("/api/pages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyWithSize(MAX_BYTES + 1)))
                .andExpect(status().is(413))
                .andReturn().getResponse();

        assertTrue(response.getContentAsString(UTF_8).contains("请求体超过大小限制"));
        assertEquals(0, createCalls);
    }

    // 在完整 JSON 后补空格，把请求正文凑到指定字节数。
    private byte[] bodyWithSize(int size) {
        String json = "{\"name\":\"body-test\",\"description\":\"\",\"schema\":[]}";
        return (json + " ".repeat(size - json.length())).getBytes(UTF_8);
    }
}