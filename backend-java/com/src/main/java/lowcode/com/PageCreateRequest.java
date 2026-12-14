package lowcode.com;

import tools.jackson.databind.JsonNode;

public record PageCreateRequest (
        String name,
        String description,
        JsonNode schema
){
}
