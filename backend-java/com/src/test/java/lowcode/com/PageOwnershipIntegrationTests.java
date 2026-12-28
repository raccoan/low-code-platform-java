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

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.data.redis.cache.RedisCacheManager;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

// 启动完整 Spring Boot 应用，使用随机端口进行真实 HTTP 测试。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PageOwnershipIntegrationTests {
    // 用于 Java 对象与 JSON 数据之间的转换。
    private final JsonMapper jsonMapper = new JsonMapper();

    // 注入项目实际使用的 Redis 缓存管理器，用于验证缓存数据。
    @Autowired
    private RedisCacheManager cacheManager;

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

    // 检查当前用户只能获取自己的测试页面。
    private void assertPageList(
            HttpClient client,
            String expectedPageId,
            int expectedVersion
    ) throws Exception {

        JsonNode pages = get(client, "/api/pages", 200)
                .get("data");

        assertEquals(1, pages.size());

        JsonNode page = pages.get(0);

        assertEquals(expectedPageId, page.get("id").asText());
        assertEquals(expectedVersion, page.get("version").asInt());
    }

    // 根据用户 ID 读取 Redis 缓存，并检查缓存中的页面数据。
    private void assertCachedPage(
            Cache cache,
            long ownerId,
            String expectedPageId,
            int expectedVersion
    ) {
        Cache.ValueWrapper wrapper = cache.get(ownerId);

        // 缓存查询应当命中。
        assertNotNull(wrapper);

        // 从缓存包装对象中取出实际保存的页面列表。
        List<?> pages = (List<?>) wrapper.get();

        assertNotNull(pages);
        assertEquals(1, pages.size());

        PageMeta page = (PageMeta) pages.get(0);

        assertEquals(expectedPageId, page.id());
        assertEquals(expectedVersion, page.version());
    }

    // 验证页面归属、缓存隔离和版本冲突保护。
    @Test
    void isolatesPagesAndRedisCache() throws Exception {

        HttpClient clientA = createClient();
        HttpClient clientB = createClient();

        String suffix = UUID.randomUUID()
                .toString()
                .replace("-", "");

        long ownerA = registerAndLogin(
                clientA, "owner_a_" + suffix
        );

        long ownerB = registerAndLogin(
                clientB, "owner_b_" + suffix
        );

        assertNotEquals(ownerA, ownerB);

        // 两个账号分别创建页面，初始画布为空。
        String createBody = jsonMapper.writeValueAsString(
                Map.of(
                        "name", "ownership-test-" + suffix,
                        "description", "",
                        "schema", List.of()
                )
        );

        JsonNode pageA = write(
                clientA, "POST", "/api/pages",
                createBody, "application/json", 201
        ).get("data");

        JsonNode pageB = write(
                clientB, "POST", "/api/pages",
                createBody, "application/json", 201
        ).get("data");

        String pageIdA = pageA.get("id").asText();
        String pageIdB = pageB.get("id").asText();

        assertNotEquals(pageIdA, pageIdB);

        // 两个账号分别查询列表，使各自的数据进入 Redis。
        assertPageList(clientA, pageIdA, 1);
        assertPageList(clientB, pageIdB, 1);

        Cache cache = cacheManager.getCache("page-list");
        assertNotNull(cache);

        // 验证 Redis 中的实际缓存按用户隔离。
        assertCachedPage(cache, ownerA, pageIdA, 1);
        assertCachedPage(cache, ownerB, pageIdB, 1);

        // A 正常查看自己的页面。
        String pathA = "/api/pages/" + pageIdA;

        assertEquals(
                pageIdA,
                get(clientA, pathA, 200)
                        .get("data").get("id").asText()
        );

        // A 正常修改自己的画布。
        String updateBody = jsonMapper.writeValueAsString(
                Map.of(
                        "expectedVersion", 1,
                        "schema", List.of(
                                Map.of(
                                        "id", "text-1",
                                        "type", "text",
                                        "props", Map.of(
                                                "text", "Saved by A"
                                        )
                                )
                        )
                )
        );

        JsonNode saved = write(
                clientA, "PUT", pathA,
                updateBody, "application/json", 200
        ).get("data");

        assertEquals(2, saved.get("version").asInt());

        // A 保存后，只清除 A 的缓存。
        assertNull(cache.get(ownerA));

        // B 的缓存仍然存在，内容保持不变。
        assertCachedPage(cache, ownerB, pageIdB, 1);

        // A 再次读取页面列表，缓存应重建为 v2。
        assertPageList(clientA, pageIdA, 2);
        assertCachedPage(cache, ownerA, pageIdA, 2);

        // B 尝试查看 A 的页面，应返回 404。
        get(clientB, pathA, 404);

        // B 使用正确的当前版本号尝试修改 A 的页面。
        String forbiddenBody = jsonMapper.writeValueAsString(
                Map.of(
                        "expectedVersion", 2,
                        "schema", List.of()
                )
        );

        write(
                clientB, "PUT", pathA,
                forbiddenBody, "application/json", 404
        );

        // B 尝试删除 A 的页面，应返回 404。
        write(
                clientB, "DELETE",
                pathA + "?expectedVersion=2",
                "", "application/json", 404
        );

        // A 使用已经过期的 v1 再次保存，应返回 409。
        String staleBody = jsonMapper.writeValueAsString(
                Map.of(
                        "expectedVersion", 1,
                        "schema", List.of()
                )
        );

        write(
                clientA, "PUT", pathA,
                staleBody, "application/json", 409
        );

        // 确认越权及旧版本请求均未改变 A 的页面。
        JsonNode current = get(clientA, pathA, 200)
                .get("data");

        assertEquals(2, current.get("version").asInt());

        assertEquals(
                "Saved by A",
                current.get("schema").get(0)
                        .get("props").get("text").asText()
        );

        // 验证失败的保存请求没有额外生成历史版本。
        JsonNode history = get(
                clientA,
                "/api/versions/page/" + pageIdA,
                200
        ).get("data");

        assertEquals(2, history.size());
        assertEquals(2, history.get(0).get("version").asInt());
        assertEquals(1, history.get(1).get("version").asInt());

        // 最后确认两个账号仍然只能获取自己的页面。
        assertPageList(clientA, pageIdA, 2);
        assertPageList(clientB, pageIdB, 1);

        // 当前页面已经保存至 v2，历史记录包含 v1 和 v2。
        String historyPath = "/api/versions/page/" + pageIdA;

// B 查询 A 的历史列表，应被拒绝。
        get(clientB, historyPath, 404);

// B 查询 A 的 v1 历史画布，应被拒绝。
        get(clientB, historyPath + "/1", 404);

// B 使用正确的当前版本号，尝试恢复 A 的历史版本。
        String restoreBody = jsonMapper.writeValueAsString(
                Map.of("expectedVersion", 2)
        );

        write(
                clientB, "POST",
                historyPath + "/1/restore",
                restoreBody, "application/json", 404
        );

// B 尝试清理 A 的旧版本，应被拒绝。
        write(
                clientB, "DELETE",
                historyPath + "?expectedVersion=2",
                "", "application/json", 404
        );

// 确认上述越权操作没有改变 A 的页面与历史。
        assertEquals(
                current,
                get(clientA, pathA, 200).get("data")
        );

        assertEquals(
                history,
                get(clientA, historyPath, 200).get("data")
        );

        // A 可以读取自己的 v1 历史快照。
        JsonNode oldSnapshot = get(
                clientA, historyPath + "/1", 200
        ).get("data");

// A 使用过期的当前版本尝试恢复，应返回 409。
        String staleRestoreBody = jsonMapper.writeValueAsString(
                Map.of("expectedVersion", 1)
        );

        write(
                clientA, "POST",
                historyPath + "/1/restore",
                staleRestoreBody, "application/json", 409
        );

// A 使用正确的当前版本恢复 v1，生成新的 v3。
        JsonNode restored = write(
                clientA, "POST",
                historyPath + "/1/restore",
                restoreBody, "application/json", 200
        ).get("data");

        assertEquals(3, restored.get("version").asInt());

// 恢复后的画布应当等于 v1 的历史画布。
        assertEquals(
                oldSnapshot.get("schema"),
                restored.get("schema")
        );

// 验证恢复操作保留已有历史版本。
        JsonNode restoredHistory = get(
                clientA, historyPath, 200
        ).get("data");

        assertEquals(3, restoredHistory.size());
        assertEquals(3, restoredHistory.get(0).get("version").asInt());
        assertEquals(2, restoredHistory.get(1).get("version").asInt());
        assertEquals(1, restoredHistory.get(2).get("version").asInt());

        // 当前版本已经是 v3，使用 v2 清理应返回 409。
        write(
                clientA, "DELETE",
                historyPath + "?expectedVersion=2",
                "", "application/json", 409
        );

// 使用正确版本清理，应删除 v1 和 v2。
        JsonNode cleared = write(
                clientA, "DELETE",
                historyPath + "?expectedVersion=3",
                "", "application/json", 200
        ).get("data");

        assertEquals(2, cleared.asInt());

// 清理后必须保留当前版本 v3。
        JsonNode remainingHistory = get(
                clientA, historyPath, 200
        ).get("data");

        assertEquals(1, remainingHistory.size());
        assertEquals(3, remainingHistory.get(0).get("version").asInt());

// 两个账号的页面列表仍然相互隔离。
        assertPageList(clientA, pageIdA, 3);
        assertPageList(clientB, pageIdB, 1);
    }


}