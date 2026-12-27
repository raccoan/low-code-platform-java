package lowcode.com;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

import java.util.HashSet;
import java.util.Set;

// 来源：Vue「保存页面」提交的 schema，由 PageService 传入。
// 用途：在写数据库前检查整棵组件树，失败时把 422 和原因交给 Controller。
@Component
public class PageSchemaValidator {

    // 分别限制组件树层数、整份 JSON 层数和组件数量，防止异常画布占用过多资源。
    private static final int MAX_DEPTH = 12;

    private static final int MAX_JSON_DEPTH = 64;

    private static final int MAX_COMPONENTS = 2000;

//    被允许的类型type
    private static final Set<String> COMPONENT_TYPES = Set.of(
            "button", "input", "row", "col", "chart", "text", "image",
            "select", "datePicker", "textarea", "switch", "radio", "divider"
    );

    // 当前组件对象允许出现的字段名。
    // 这些名字用于检查组件这一层，props 和 style 内部有各自的字段。
    private static final Set<String> ALLOWED_COMPONENT_FIELDS = Set.of(
            "id", "type", "props", "style", "children"
    );

    // 整份画布的入口。每次校验都新建一个集合，记录这份画布用过的 ID。
    public void validateDocument(JsonNode schema) {
        if (schema == null || !schema.isArray()) {
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_CONTENT, "画布 schema 必须是数组");
        }

        validateComponents(schema, new HashSet<>(), 1);
//        检查完组件结构 开始检查JSON深度
        validateJsonDepth(schema,0);
    }

    // 校验当前这一层。子层继续使用同一个 seenIds，才能检查跨层重复。
    private void validateComponents(JsonNode components, Set<String> seenIds, int depth) {
        if (depth > MAX_DEPTH) {
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_CONTENT, "组件嵌套层数超过限制");
        }

        for (JsonNode component : components) {
            if (!component.isObject()) {
                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_CONTENT, "画布里的每个组件必须是对象");
            }

            String id = component.path("id").stringValue("");
            String type = component.path("type").stringValue("");

            if (id.isBlank() || id.codePointCount(0, id.length()) > 128) {
                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_CONTENT, "组件 ID 必须非空且不超过 128 个字符");
            }

            // add 返回 false，说明这份画布里之前已经出现过这个 ID。
            if (!seenIds.add(id)) {
                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_CONTENT, "组件 ID 重复：" + id);
            }

            if (seenIds.size() > MAX_COMPONENTS) {
                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_CONTENT, "组件数量超过限制");
            }

            if (!COMPONENT_TYPES.contains(type)) {
                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_CONTENT, "组件类型不受支持");
            }

            if (!component.path("props").isObject()) {
                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_CONTENT, "组件的 props 必须是对象");
            }

            // 当前组件来自 Vue 提交的画布。逐个检查这一层的字段名，发现拼错的字段时给出提示。
            for (String fieldName : component.propertyNames()) {
                if (!ALLOWED_COMPONENT_FIELDS.contains(fieldName)) {
                    throw new ResponseStatusException(
                            HttpStatus.UNPROCESSABLE_CONTENT, "未知组件字段：" + fieldName);
                }
            }

// 组件可以省略 style。提供 style 时，前端应提交一个 JSON 对象。
            JsonNode style = component.get("style");
            if (style != null && !style.isObject()) {
                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_CONTENT, "组件的 style 必须是对象");
            }

            // children 可以省略。提供时必须是数组。
            JsonNode children = component.get("children");
            if (children == null) {
                continue;
            }
            if (!children.isArray()) {
                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_CONTENT, "children 必须是数组");
            }
            if (children.size() > 0) {
                if (!"row".equals(type) && !"col".equals(type)) {
                    throw new ResponseStatusException(
                            HttpStatus.UNPROCESSABLE_CONTENT, "只有 row 和 col 能包含子组件");
                }

                // 进入下一层，所以深度加一。ID 集合继续沿用。
                validateComponents(children, seenIds, depth + 1);
            }
        }
    }

    // 递归检查所有 JSON 对象和数组（含 props/style 内部），防止非组件字段超深嵌套。
    private void validateJsonDepth(JsonNode schema, int depth) {
        if (depth > MAX_JSON_DEPTH) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,"JSON数据嵌套过深");
        }
        if (!schema.isObject() && !schema.isArray()) {
            return;
        }
        for  (JsonNode component : schema) {
            validateJsonDepth(component, depth + 1);
        }
    }
}