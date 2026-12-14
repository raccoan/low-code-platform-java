package lowcode.com;

import tools.jackson.databind.JsonNode;

// 接收保存修改时的画布，以及用户开始编辑时看到的版本号。
public record PageUpdateRequest(
        JsonNode schema,
        Integer expectedVersion
) {
}
