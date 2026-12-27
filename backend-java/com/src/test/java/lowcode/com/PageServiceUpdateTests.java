package lowcode.com;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

class PageServiceUpdateTests {

    @Test
    void rejectsStaleSaveWithoutInsertingVersion() {
        // 模拟数据库里仍有这张页面，当前版本已经是 v3。
        var schema = new JsonMapper().readTree("[]");
        var current = new PageDetail("page-1", "测试页", "", "", "", 3, schema);

        assertSaveRejected(Optional.of(current), 409);
    }

    @Test
    void rejectsMissingPageWithoutInsertingVersion() {
        // 模拟保存时已经查不到该页面。
        assertSaveRejected(Optional.empty(), 404);
    }

    // 两个用例都模拟更新 0 行，只改变查询结果和预期状态码。
    private void assertSaveRejected(Optional<PageDetail> existingPage, int expectedStatus) {
        PageRepository repository = new PageRepository(null,null) {
            @Override
            public int updateSchemaIFVersionMatches(
                    String id, int expectedVersion, String schemaJson,Long ownerId) {
                assertEquals("page-1", id);
                assertEquals(2, expectedVersion);
                assertEquals(1L, ownerId);
                return 0;
            }

            @Override
            public Optional<PageDetail> findOwnedById(
                    String id,
                    Long ownerId
            ) {
                return existingPage;
            }

            @Override
            public void insertVersion(String pageId, int version, String schemaJson) {
                fail("更新被拒绝时不能写入历史版本");
            }
        };

        // 使用真实的 Service 和校验器。空画布合法，所以能走到版本检查。
        var service = new PageService(repository, new PageSchemaValidator(), event -> {});
        var request = new PageUpdateRequest(new JsonMapper().readTree("[]"), 2);

        var error = assertThrows(ResponseStatusException.class,
                () -> service.updatePage("page-1", request,1L));

        assertEquals(expectedStatus, error.getStatusCode().value());
    }
}