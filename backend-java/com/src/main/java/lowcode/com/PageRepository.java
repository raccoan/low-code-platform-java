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

//数据库操作
@Repository
public class PageRepository {

    private final JsonMapper jsonMapper;

    private final PageVersionMapper pageVersionMapper;

    public PageRepository(JsonMapper jsonMapper, PageVersionMapper pageVersionMapper) {

        this.jsonMapper = jsonMapper;
        this.pageVersionMapper = pageVersionMapper;
    }

    public List<PageMeta> findAll(Long ownerId){
        return pageVersionMapper.findPages(ownerId);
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
            String schemaJson,
            Long ownerId

    ){
        pageVersionMapper.insertPage(id, name, nameKey, description, schemaJson,ownerId);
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

    // 由持有事务的 Service 调用，行锁会一直持有到事务结束。
    public Integer lockCurrentVersion(String pageId) {
        return pageVersionMapper.lockCurrentVersion(pageId);
    }

    public int deleteOlderVersions(String pageId, int currentVersion) {
        return pageVersionMapper.deleteOlderVersions(pageId, currentVersion);
    }

    // 查询页面的历史版本，最新版本在前。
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
    public int deleteIFVersionMatches(String pageId,int expectedVersion) {
        return pageVersionMapper.deletePageIfVersionMatches(pageId,expectedVersion);
    }

    // 将三个改名参数传给 Mapper，并把影响行数交还 Service。
    public int renamePage(String id, String name, String nameKey) {
        return pageVersionMapper.renamePage(id, name, nameKey);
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
