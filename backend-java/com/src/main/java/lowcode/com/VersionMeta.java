package lowcode.com;

// 历史版本列表的一行摘要：返回快照 ID、版本号及保存时间，不包含完整画布。
public record VersionMeta(
        String id,
        int version,
        String createdAt
) {
}
