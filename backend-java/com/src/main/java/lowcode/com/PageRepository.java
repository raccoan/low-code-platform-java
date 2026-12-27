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

// 页面数据访问层：委托 MyBatis Mapper 执行 SQL，并将查询结果转换为业务响应对象。
@Repository
public class PageRepository {

    private final JsonMapper jsonMapper;

    private final PageVersionMapper pageVersionMapper;

    // 注入 Mapper 代理和 JSON 解析器，集中处理数据库列映射。
    public PageRepository(JsonMapper jsonMapper, PageVersionMapper pageVersionMapper) {

        this.jsonMapper = jsonMapper;
        this.pageVersionMapper = pageVersionMapper;
    }

    // 传入用户 ID，让 Mapper 返回该用户的页面摘要。
    public List<PageMeta> findAll(Long ownerId){
        return pageVersionMapper.findPages(ownerId);
    }

    // 按 ID 回读内部已创建页面；对外详情查询使用带归属条件的方法。
    public Optional<PageDetail> findById(String id) {
        return mapPageDetail(
                pageVersionMapper.findPageById(id)
        );
    }

    // 查询属于指定用户的页面。
    public Optional<PageDetail> findOwnedById(
            String id,
            Long ownerId
    ) {
        return mapPageDetail(
                pageVersionMapper.findOwnedPageById(id, ownerId)
        );
    }

    // 集中转换详情：空行返回 Optional.empty，并用 Jackson 把画布 JSON 文本解析为节点。
    private Optional<PageDetail> mapPageDetail(
            Map<String, Object> row
    ) {
        if (row == null) {
            return Optional.empty();
        }

        String schemaJson = (String) row.get("schemaJson");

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

    // 将页面内容与真实所属用户 ID 交给 Mapper，写入主表。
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

    // 新建页面时同时保存 v1 初始画布快照。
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

    // 同时匹配页面 ID、版本号和所属用户，返回影响行数供 Service 判断冲突。
public int updateSchemaIFVersionMatches(
        String id,
        int expectedVersion,
        String schemaJson,
        Long ownerId
) {
    return pageVersionMapper.updateSchemaIfVersionMatches(
            id, expectedVersion, schemaJson, ownerId
    );
}




//    通过主键查询页面是否存在
    public boolean existsById(String pageId){
       return pageVersionMapper.existsById(pageId);
    }

//    查询所属用户页面是否存在
public boolean existsOwnedById(String pageId, Long ownerId) {
    return pageVersionMapper.existsOwnedById(pageId, ownerId);
}
    // 由持有事务的 Service 调用，行锁会一直持有到事务结束。
    public Integer lockCurrentVersion(String pageId) {
        return pageVersionMapper.lockCurrentVersion(pageId);
    }

    // 按页面 ID 删除低于当前版本的历史快照，返回实际删除数量。
    public int deleteOlderVersions(String pageId, int currentVersion) {
        return pageVersionMapper.deleteOlderVersions(pageId, currentVersion);
    }

    // 锁定所属当前页并返回当前版本；无权或不存在返回 null，供恢复事务使用。
    public Integer lockOwnedCurrentVersion(
            String pageId,
            Long ownerId
    ) {
        return pageVersionMapper.lockOwnedCurrentVersion(
                pageId, ownerId
        );
    }

    // 查询页面的历史版本，最新版本在前。
    public List<VersionMeta> findVersionByPageId(String pageId){
        return pageVersionMapper.findByPageId(pageId);
    }

    // 按页面 ID 与版本读历史快照，解析 JSON 文本并构造 VersionDetail。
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

    // 删除 ID、版本、所属用户均匹配的页面，将主表影响行数返回 Service。
public int deleteIFVersionMatches(
        String pageId,
        int expectedVersion,
        Long ownerId
) {
    return pageVersionMapper.deletePageIfVersionMatches(
            pageId, expectedVersion, ownerId
    );
}

    // 将页面 ID、新名称、名称规范值及所属用户 ID 传给 Mapper，返回更新行数。
    public int renamePage(
            String id,
            String name,
            String nameKey,
            Long ownerId
    ) {
        return pageVersionMapper.renamePage(
                id, name, nameKey, ownerId
        );
    }
    // 早期 JDBC 的摘要行转换方法；列表已迁移 MyBatis，此方法暂无调用方。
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
