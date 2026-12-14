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

//数据库操作 使用jdbcTemplate执行页面相关SQL 并把查询结果转换为Java对象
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

    public void insertInitialVersion(String pageId,String schemaJson){
        insertVersion(pageId,1,schemaJson);
    }

    public void insertVersion(
            String pageId,
            int version,
            String schemaJson
    ) {
        String sql = """
                INSERT INTO lc_page_versions (id,page_id,version,`schema`,created_at)
                VALUES (REPLACE(UUID(),'-',''),?,?,?,UTC_TIMESTAMP())
                """;
        jdbcTemplate.update(sql,pageId,version,schemaJson);
    }


    //带条件的更新
    //只有数据库里的版本号为expectedVersion才将画布版本+1
    public int updateSchemaIFVersionMatches(
            String id,
            int expectedVersion,
            String schemaJson
    ){
        String sql = """
                UPDATE lc_pages
                SET `schema` = ?,revision = revision + 1,updated_at = UTC_TIMESTAMP()
                WHERE id = ? AND revision = ? 
                """;
        return jdbcTemplate.update(sql,schemaJson,id,expectedVersion);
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
