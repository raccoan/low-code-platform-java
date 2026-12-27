package lowcode.com;

import org.apache.ibatis.annotations.*;

import java.util.List;
import java.util.Map;

@Mapper
public interface PageVersionMapper {
//    查页面存在
    @Select("""
            SELECT EXISTS(
                    SELECT 1
                FROM lc_pages
                WHERE id = #{pageId}
            )
            
            """)
    boolean existsById(@Param("pageId") String pageId);

//    查历史列表
    @Select(
            """
            SELECT id,
                   version,
                   DATE_FORMAT(created_at, '%Y-%m-%dT%H:%i:%sZ') AS created_at_utc
            FROM lc_page_versions
            WHERE page_id = #{pageId}
            ORDER BY version DESC
            """)
    @ConstructorArgs({
            @Arg(column = "id",javaType = String.class),
            @Arg(column = "version",javaType = int.class),
            @Arg(column = "created_at_utc",javaType = String.class)

    })
    List<VersionMeta> findByPageId(@Param("pageId")String pageId);


//    查看历史版本的schema
    @Select("""
            SELECT id,
                   version,
                   DATE_FORMAT(created_at,'%Y-%m-%dT%H:%i:%sZ') AS created_at_utc,
                   page_id,
                   `schema`
                FROM lc_page_versions
            WHERE page_id = #{pageId} AND version = #{version}
            """)

    @Results({
            @Result(column = "id" ,property = "id",javaType = String.class),
            @Result(column = "version",property = "version",javaType = Integer.class),
            @Result(column = "created_at_utc",property = "createdAt",javaType = String.class),
            @Result(column =  "page_id",property = "pageId",javaType = String.class),
            @Result(column = "schema",property = "schemaJson",javaType = String.class)
    })
    Map<String,Object> findVersionDetail(
            @Param("pageId") String pageId,
            @Param("version") int version
    );

//    更新当前画布，当数据库版本==前端预期版本时，才更新并升级。
@Update("""
    UPDATE lc_pages
    SET `schema` = #{schemaJson},
        revision = revision + 1,
        updated_at = UTC_TIMESTAMP()
    WHERE id = #{id}
      AND revision = #{expectedVersion}
      AND owner_id = #{ownerId}
    """)
int updateSchemaIfVersionMatches(
        @Param("id") String id,
        @Param("expectedVersion") int expectedVersion,
        @Param("schemaJson") String schemaJson,
        @Param("ownerId") Long ownerId
);

//    把新版本的画布写入历史表
    @Insert("""
                INSERT INTO lc_page_versions (id,page_id,version,`schema`,created_at)
                VALUES (
                        REPLACE(UUID(),'-',''),
                        #{pageId},
                        #{version},
                        #{schemaJson},
                        UTC_TIMESTAMP()
                )
            """)
    void insertVersion(
            @Param("pageId") String pageId,
            @Param("version") int version,
            @Param("schemaJson") String schemaJson
    );

    // ③ 读取当前页。保存成功后用于返回详情，条件更新失败后也用它判断页面是否存在。
    @Select("""
        SELECT id,
               name,
               description,
               DATE_FORMAT(created_at, '%Y-%m-%dT%H:%i:%sZ') AS created_at_utc,
               DATE_FORMAT(updated_at, '%Y-%m-%dT%H:%i:%sZ') AS updated_at_utc,
               revision,
               `schema`
        FROM lc_pages
        WHERE id = #{id}
        """)
    @Results(id = "pageDetailRow",value={
            @Result(column = "id", property = "id", javaType = String.class),
            @Result(column = "name", property = "name", javaType = String.class),
            @Result(column = "description", property = "description", javaType = String.class),
            @Result(column = "created_at_utc", property = "createdAt", javaType = String.class),
            @Result(column = "updated_at_utc", property = "updatedAt", javaType = String.class),
            @Result(column = "revision", property = "version", javaType = Integer.class),
            @Result(column = "schema", property = "schemaJson", javaType = String.class)
    })
    Map<String, Object> findPageById(@Param("id") String id);

    // 同时根据页面 ID 与所属用户 ID 查询页面详情。
    @Select("""
    SELECT id,
           name,
           description,
           DATE_FORMAT(created_at, '%Y-%m-%dT%H:%i:%sZ') AS created_at_utc,
           DATE_FORMAT(updated_at, '%Y-%m-%dT%H:%i:%sZ') AS updated_at_utc,
           revision,
           `schema`
    FROM lc_pages
    WHERE id = #{id}
      AND owner_id = #{ownerId}
    """)
    @ResultMap("pageDetailRow")
    Map<String, Object> findOwnedPageById(
            @Param("id") String id,
            @Param("ownerId") Long ownerId
    );

    // 查询「打开页面」弹窗所需的摘要，按创建时间倒序，同一时间按 ID 倒序。
    @Select("""
        SELECT id,
               name,
               description,
               DATE_FORMAT(created_at, '%Y-%m-%dT%H:%i:%sZ') AS created_at_utc,
               DATE_FORMAT(updated_at, '%Y-%m-%dT%H:%i:%sZ') AS updated_at_utc,
               revision
        FROM lc_pages
        WHERE owner_id = #{ownerId}
        ORDER BY created_at DESC, id DESC
        """)
// 按现有 PageMeta 构造器的参数顺序传值。
    @ConstructorArgs({
            @Arg(column = "id", javaType = String.class),
            @Arg(column = "name", javaType = String.class),
            @Arg(column = "description", javaType = String.class),
            @Arg(column = "created_at_utc", javaType = String.class),
            @Arg(column = "updated_at_utc", javaType = String.class),
            @Arg(column = "revision", javaType = int.class)
    })
    List<PageMeta> findPages(@Param("ownerId") Long ownerId);


    // 写入新建页面的当前记录，初始版本为 1，创建和更新时间统一用 UTC。
    @Insert("""
        INSERT INTO lc_pages
            (id, name, name_key, description, `schema`, revision, created_at, updated_at,owner_id)
        VALUES
            (#{id}, #{name}, #{nameKey}, #{description}, #{schemaJson},
             1, UTC_TIMESTAMP(), UTC_TIMESTAMP(),#{ownerId})
        """)
    void insertPage(
            @Param("id") String id,
            @Param("name") String name,
            @Param("nameKey") String nameKey,
            @Param("description") String description,
            @Param("schemaJson") String schemaJson,
            @Param("ownerId") Long ownerId
    );

    // 锁定当前页面，串行处理同一页面的清理、保存与恢复。
    // 锁定当前页面，供现有的旧版本清理业务使用。
    @Select("SELECT revision FROM lc_pages WHERE id = #{pageId} FOR UPDATE")
    Integer lockCurrentVersion(@Param("pageId") String pageId);
    // 只有页面属于当前用户时，才能取得该行的锁。
    @Select("""
    SELECT revision
    FROM lc_pages
    WHERE id = #{pageId}
      AND owner_id = #{ownerId}
    FOR UPDATE
    """)
    Integer lockOwnedCurrentVersion(
            @Param("pageId") String pageId,
            @Param("ownerId") Long ownerId
    );

    // 删除当前页的旧快照，保留当前版本。
    @Delete("""
            DELETE FROM lc_page_versions
            WHERE page_id = #{pageId} AND version < #{currentVersion}
            """)
    int deleteOlderVersions(
            @Param("pageId") String pageId,
            @Param("currentVersion") int currentVersion
    );

    // 仅删除 ID 和预期版本都匹配的页面，返回主表实际删除的行数。
    @Delete("""
        DELETE FROM lc_pages
        WHERE id = #{pageId}
          AND revision = #{expectedVersion}
        """)
    int deletePageIfVersionMatches(
            @Param("pageId") String pageId,
            @Param("expectedVersion") int expectedVersion
    );

    // 按原页面 ID 更新显示名称，以及用于重名检查的规范化名称。
    @Update("""
        UPDATE lc_pages
        SET name = #{name}, name_key = #{nameKey}
        WHERE id = #{id}
        """)
    int renamePage(
            @Param("id") String id,
            @Param("name") String name,
            @Param("nameKey") String nameKey
    );
}
