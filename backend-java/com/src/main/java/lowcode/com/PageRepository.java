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
import java.util.Map;
import java.util.Optional;

//数据库操作 使用jdbcTemplate执行页面相关SQL 并把查询结果转换为Java对象
@Repository
public class PageRepository {
    private final JdbcTemplate jdbcTemplate;
    private final JsonMapper jsonMapper;

    private final PageVersionMapper pageVersionMapper;

    public PageRepository(JdbcTemplate jdbcTemplate, JsonMapper jsonMapper, PageVersionMapper pageVersionMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.jsonMapper = jsonMapper;
        this.pageVersionMapper = pageVersionMapper;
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
//        查询当前页面详情 查询不到返回空结果
        Map<String,Object> row = pageVersionMapper.findPageById(id);
        if (row == null){
            return Optional.empty();
        }

//        复用JSON解析逻辑 把数据库的画布文本还原为结构化JSON
        String schemaJson = (String)row.get("schemaJson");
        PageDetail detail = new PageDetail(
                (String) row.get("id"),
                (String) row.get("name"),
                (String) row.get("description"),
                (String) row.get("createdAt"),
                (String) row.get("updatedAt"),
                (Integer) row.get("version"),
                jsonMapper.readTree(schemaJson)
        );
        return Optional.of(detail);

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

//    插入历史快照 复用
    public void insertVersion(
            String pageId,
            int version,
            String schemaJson
    ) {
        pageVersionMapper.insertVersion(pageId,version,schemaJson);
    }

//    尝试更新
// 只在当前版本等于前端预期版本时更新画布，返回影响行数供 Service 判断冲突。
public int updateSchemaIFVersionMatches(String id, int expectedVersion, String schemaJson) {
    return pageVersionMapper.updateSchemaIfVersionMatches(id, expectedVersion, schemaJson);
}




//    通过主键查询页面是否存在
    public boolean existsById(String pageId){
       return pageVersionMapper.existsById(pageId);
    }

//    查指定最新版本 最新在前
    public List<VersionMeta> findVersionByPageId(String pageId){
        return pageVersionMapper.findByPageId(pageId);
    }

//    对历史记录查看schema
public Optional<VersionDetail> findVersionDetail(String pageId,int version) {
    Map<String,Object> row = pageVersionMapper.findVersionDetail(pageId,version);
    if (row==null){
            return Optional.empty();
        }

    String schemaJson = (String) row.get("schemaJson");
    VersionDetail detail = new VersionDetail(
            (String)row.get("id"),
            (Integer)row.get("version"),
            (String)row.get("createdAt"),
            (String)row.get("pageId"),
            jsonMapper.readTree(schemaJson)
        );
    return Optional.of(detail);
    }

//    找到需要删除的页面
    public int deleteIFVersionMatches(String pageId,int expectedVersion){
        String sql = """
                DELETE FROM lc_pages
                WHERE id = ? AND revision = ?
                """;
                return jdbcTemplate.update(sql,pageId,expectedVersion);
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
