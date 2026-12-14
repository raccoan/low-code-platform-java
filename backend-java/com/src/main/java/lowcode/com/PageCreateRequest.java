// 接收 Vue 新建页面时提交的名称、描述和画布内容。
package lowcode.com;

import tools.jackson.databind.JsonNode;

public record PageCreateRequest (
        String name,
        String description,
        JsonNode schema
){
}
