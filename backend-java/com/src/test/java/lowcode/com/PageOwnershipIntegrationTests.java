package lowcode.com;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.util.Map;
import java.util.UUID;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;

// 启动完整 Spring Boot 应用，使用随机端口进行真实 HTTP 测试。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PageOwnershipIntegrationTests {
    // 用于 Java 对象与 JSON 数据之间的转换。
    private final JsonMapper jsonMapper = new JsonMapper();

    // 获取测试期间 Spring Boot 实际使用的端口。
    @LocalServerPort
    private int port;

    // 每个客户端维护自己的 Cookie，模拟独立登录的浏览器。
    private HttpClient createClient() {
        CookieManager cookieManager = new CookieManager();
        cookieManager.setCookiePolicy(CookiePolicy.ACCEPT_ALL);

        return HttpClient.newBuilder()
                .cookieHandler(cookieManager)
                .build();
    }

    // 发送 GET 请求，检查状态码并读取返回的 JSON。
    private JsonNode get(
            HttpClient client,
            String path,
            int expectedStatus
    ) throws Exception {

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .GET()
                .build();

        HttpResponse<String> response = client.send(
                request,
                HttpResponse.BodyHandlers.ofString()
        );

        assertEquals(expectedStatus, response.statusCode());

        return jsonMapper.readTree(
                response.body().isBlank() ? "{}" : response.body()
        );
    }

    // 发送写请求前，获取当前用户会话对应的 CSRF Token。
    private JsonNode write(
            HttpClient client,
            String method,
            String path,
            String body,
            String contentType,
            int expectedStatus
    ) throws Exception {

        JsonNode csrf = get(client, "/api/auth/csrf", 200);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("Content-Type", contentType)
                .header(
                        csrf.get("headerName").asText(),
                        csrf.get("token").asText()
                )
                .method(
                        method,
                        HttpRequest.BodyPublishers.ofString(body)
                )
                .build();

        HttpResponse<String> response = client.send(
                request,
                HttpResponse.BodyHandlers.ofString()
        );

        assertEquals(expectedStatus, response.statusCode());

        return jsonMapper.readTree(
                response.body().isBlank() ? "{}" : response.body()
        );
    }

    // 注册独立测试账号、登录并返回当前用户 ID。
    private long registerAndLogin(
            HttpClient client,
            String username
    ) throws Exception {

        String password = "test123456";

        // 将注册参数转换为 JSON。
        String registerBody = jsonMapper.writeValueAsString(
                Map.of(
                        "username", username,
                        "password", password
                )
        );

        write(
                client,
                "POST",
                "/api/auth/register",
                registerBody,
                "application/json",
                201
        );

        // Spring Security 登录接口接收表单格式。
        String loginBody =
                "username=" + username + "&password=" + password;

        write(
                client,
                "POST",
                "/api/auth/login",
                loginBody,
                "application/x-www-form-urlencoded",
                200
        );

        // 登录后由后端确认当前 Session 对应的真实身份。
        JsonNode user = get(client, "/api/auth/me", 200)
                .get("data");

        assertEquals(username, user.get("username").asText());

        return user.get("id").asLong();
    }

    // 验证没有登录的用户无法获取页面列表。
    @Test
    void rejectsAnonymousPageAccess() throws Exception {

        HttpClient client = HttpClient.newHttpClient();

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/api/pages"))
                .GET()
                .build();

        HttpResponse<String> response = client.send(
                request,
                HttpResponse.BodyHandlers.ofString()
        );

        // 未登录的请求应该返回 HTTP 401。
        assertEquals(401, response.statusCode());
    }


    // 验证两个用户的登录身份和退出状态彼此独立。
    @Test
    void isolatesUserSessions() throws Exception {

        HttpClient clientA = createClient();
        HttpClient clientB = createClient();

        // 生成唯一用户名，避免重复运行时发生用户名冲突。
        String suffix = UUID.randomUUID()
                .toString()
                .replace("-", "");

        long userIdA = registerAndLogin(
                clientA, "test_a_" + suffix
        );

        long userIdB = registerAndLogin(
                clientB, "test_b_" + suffix
        );

        // 两个账号必须具有不同的数据库用户 ID。
        assertNotEquals(userIdA, userIdB);

        // B 登录后，A 的客户端仍然代表 A。
        assertEquals(
                userIdA,
                get(clientA, "/api/auth/me", 200)
                        .get("data").get("id").asLong()
        );

        // 验证 B 的身份。
        assertEquals(
                userIdB,
                get(clientB, "/api/auth/me", 200)
                        .get("data").get("id").asLong()
        );

        // A 退出后，应无法继续获取登录身份。
        write(
                clientA, "POST", "/api/auth/logout",
                "", "application/json", 200
        );

        get(clientA, "/api/auth/me", 401);

        // B 的 Session 仍然有效。
        get(clientB, "/api/auth/me", 200);
    }
}