// 打开或保存页面后返回的完整数据，包含还原画布需要的 schema。
package lowcode.com;

import tools.jackson.databind.JsonNode;


public record PageDetail (
        String id,
        String name,
        String description,
        String createdAt,
        String updatedAt,
        int version,
        JsonNode schema
        ){

}
