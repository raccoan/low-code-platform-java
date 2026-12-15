package lowcode.com;

//在存入数据库之前进行顶层组件的检验 来自vue页面<保存页面>提交的schema

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

import java.util.Set;

@Component
public class PageSchemaValidator {
//    检查type
    private static final Set<String> COMPONENT_TYPES = Set.of(
            "button", "input", "row", "col", "chart", "text", "image",
            "select", "datePicker", "textarea", "switch", "radio", "divider"
    );

    public void validateRootComponents(JsonNode schema){
        if (schema == null || !schema.isArray()){
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_CONTENT,"画布schema必须是数组"
            );

        }
        //循环检查
    for (JsonNode node : schema){
        if(!node.isObject()){
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,"画布里的每个组件必须是对象");
            }
        String id = node.path("id").stringValue("");
        String type = node.path("type").stringValue("");
        if (id.isBlank()){
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,"组件必须有非空字符串ID");
            }
        if (!COMPONENT_TYPES.contains(type)){
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,"组件类型不受支持");
            }
        if(!node.path("props").isObject()){
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,"组件的props必须是对象");
        }

        }
    }
}
