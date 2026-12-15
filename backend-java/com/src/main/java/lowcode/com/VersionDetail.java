package lowcode.com;

import tools.jackson.databind.JsonNode;

// 来源：Repository 从 MySQL 的历史版本表读取一条快照。
// 用途：把该版本的元信息和画布数据一起返回给 Vue 的「查看 Schema」弹窗。

public record VersionDetail(
        String id,
        int version,
        String createdAt,
        String pageId,
        JsonNode schema
) {
}
