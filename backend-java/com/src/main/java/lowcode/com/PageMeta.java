package lowcode.com;
// 页面列表的单行数据，包含名称、时间和版本等摘要字段。
public record PageMeta (
        String id,
        String name,
        String description,
        String createdAt,
        String updatedAt,
        int version
){


}
