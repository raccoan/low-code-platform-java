package lowcode.com;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.util.Optional;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class PageServiceUpdateTests {

    // 模拟两个账号，验证历史查询与清理只使用认证用户的 ID。
    @Test
    void historyAccessRequiresOwnershipAndCurrentVersion() {
        PageRepository repository = mock(PageRepository.class);
        PageService service = new PageService(repository, new PageSchemaValidator(), event -> {});
        VersionMeta version = new VersionMeta("version-1", 1, "2026-12-27T00:00:00Z");
        VersionDetail detail = new VersionDetail("version-1", 1,
                "2026-12-27T00:00:00Z", "page-1", new JsonMapper().readTree("[]"));

        when(repository.existsOwnedById("page-1", 1L)).thenReturn(true);
        when(repository.findVersionByPageId("page-1", 1L)).thenReturn(List.of(version));
        when(repository.findVersionDetail("page-1", 1, 1L)).thenReturn(Optional.of(detail));
        when(repository.findVersionDetail("page-1", 1, 2L)).thenReturn(Optional.empty());
        when(repository.lockOwnedCurrentVersion("page-1", 1L)).thenReturn(3);
        // MyBatis 查询不到所属页面时返回 null，显式模拟该返回值。
        when(repository.lockOwnedCurrentVersion("page-1", 2L)).thenReturn(null);
        when(repository.deleteOlderVersions("page-1", 3, 1L)).thenReturn(2);

        assertEquals(List.of(version), service.listVersions("page-1", 1L).orElseThrow());
        assertEquals(detail, service.getVersionDetail("page-1", 1, 1L).orElseThrow());
        assertTrue(service.listVersions("page-1", 2L).isEmpty());
        assertTrue(service.getVersionDetail("page-1", 1, 2L).isEmpty());
        verify(repository, never()).findVersionByPageId("page-1", 2L);

        // 非所属用户与旧版本请求都不能进入删除 SQL。
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> service.clearOlderVersions("page-1", 3, 2L)).getStatusCode().value());
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.clearOlderVersions("page-1", 2, 1L)).getStatusCode().value());
        verify(repository, never()).deleteOlderVersions(anyString(), anyInt(), anyLong());

        assertEquals(2, service.clearOlderVersions("page-1", 3, 1L));
        verify(repository).deleteOlderVersions("page-1", 3, 1L);
    }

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
