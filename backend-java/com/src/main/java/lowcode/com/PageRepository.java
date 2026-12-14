package lowcode.com;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import javax.swing.text.html.Option;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.time.ZoneOffset;
import java.time.LocalDateTime;
import java.util.Optional;

//数据库操作
@Repository
public class PageRepository {
    private final JdbcTemplate jdbcTemplate;
    private final JsonMapper jsonMapper;
    public PageRepository(JdbcTemplate jdbcTemplate, JsonMapper jsonMapper){
        this.jdbcTemplate = jdbcTemplate;
        this.jsonMapper = jsonMapper;
    }

    public List<PageMeta> findAll(){
        String sql = """
                SELECT id,name,description,created_at,updated_at,revision
                FROM lc_pages
                ORDER BY created_at DESC,id DESC
                """;
        return jdbcTemplate.query(sql,(row,rowNnumber)->mapPageMeta(row));
    }

    public Optional<PageDetail> findById(String id) {
        String sql = """
                SELECT id,name,description,created_at,updated_at,revision,`schema`
                FROM lc_pages
                WHERE id = ?
                
                """;
        List<PageDetail> pages = jdbcTemplate.query(sql,(row,rowNumber)->{
            PageMeta meta = mapPageMeta(row);
            return new PageDetail(
                    meta.id(), meta.name(), meta.description(),
                    meta.createdAt(), meta.updatedAt(), meta.version(),
                    jsonMapper.readTree(row.getString("schema"))
            );
        },id);
        return pages.stream().findFirst();
    }

    public void insertPage(
            String id,
            String name,
            String nameKey,
            String description,
            String schemaJson

    ){
        String sql = """
                INSERT INTO lc_pages
                    (id,name,name_key,description,`schema`,revision,created_at,updated_at)
                VALUES(?,?,?,?,?,1,UTC_TIMESTAMP(),UTC_TIMESTAMP())
                
                """;
        jdbcTemplate.update(sql,id,name,nameKey,description,schemaJson);
    }

    public void insertInitialVersion(String pageId, String schemaJson) {
        String sql = """
            INSERT INTO lc_page_versions
                (id, page_id, version, `schema`, created_at)
            VALUES (REPLACE(UUID(), '-', ''), ?, 1, ?, UTC_TIMESTAMP())
            """;

        jdbcTemplate.update(sql, pageId, schemaJson);
    }



    private PageMeta mapPageMeta(ResultSet row) throws SQLException {
        return new PageMeta(
                row.getString("id"),
                row.getString("name"),
                row.getString("description"),
                row.getObject("created_at", LocalDateTime.class)
                        .toInstant(ZoneOffset.UTC).toString(),
                row.getObject("updated_at", LocalDateTime.class)
                        .toInstant(ZoneOffset.UTC).toString(),
                row.getInt("revision")
        );
    }
}
