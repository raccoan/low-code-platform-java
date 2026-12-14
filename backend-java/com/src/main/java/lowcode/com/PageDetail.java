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
