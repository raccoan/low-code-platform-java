package lowcode.com;

import org.apache.ibatis.annotations.*;

import java.util.List;
import java.util.Map;

// 页面和历史版本的 SQL 接口：MyBatis 创建代理，负责参数绑定、执行 SQL 与结果映射。
@Mapper
public interface PageVersionMapper {
    // 按页面 ID 判断存在，目前供待迁移权限的历史列表调用。
    @Select("""
            SELECT EXISTS(
                    SELECT 1
                FROM lc_pages
                WHERE id = #{pageId}
            )
            
            """)
    boolean existsById(@Param("pageId") String pageId);

    // 只检查页面 ID 和用户归属，无需读取画布，用于权限失败分流。
    @Select("""
    SELECT EXISTS (
        SELECT 1
        FROM lc_pages
        WHERE id = #{pageId}
          AND owner_id = #{ownerId}
    )
    """)
    boolean existsOwnedById(
            @Param("pageId") String pageId,
            @Param("ownerId") Long ownerId
    );
    // 查询指定页面的历史摘要并按版本倒序返回，构造现有 VersionMeta。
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


    // 通过页面 ID 与版本号读取历史快照，@Results 映射时间、JSON 字符串等字段。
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

    // 页面 ID、预期版本、用户归属同一步匹配，成功才更新画布并增加 revision。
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

    // 内部按 ID 回读当前页面，并命名 pageDetailRow 供所属页面详情查询复用。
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

    // 只查询属于当前用户的页面，@ResultMap 复用 pageDetailRow 的列映射。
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

    // 查询指定用户的页面摘要，按创建时间倒序，同一时间按 ID 倒序。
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

    // 当前旧版本清理入口使用的行锁，历史权限迁移后将改用所属页面锁。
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

    // ID、预期版本、所属用户均匹配才删除；外键级联清历史，返回主表影响行数。
    @Delete("""
    DELETE FROM lc_pages
    WHERE id = #{pageId}
      AND revision = #{expectedVersion}
      AND owner_id = #{ownerId}
    """)
    int deletePageIfVersionMatches(
            @Param("pageId") String pageId,
            @Param("expectedVersion") int expectedVersion,
            @Param("ownerId") Long ownerId
    );

    // 按 ID 与所属用户修改显示名称和规范化名称，数据库唯一约束负责重名检查。
    @Update("""
    UPDATE lc_pages
    SET name = #{name}, name_key = #{nameKey}
    WHERE id = #{id}
      AND owner_id = #{ownerId}
    """)
    int renamePage(
            @Param("id") String id,
            @Param("name") String name,
            @Param("nameKey") String nameKey,
            @Param("ownerId") Long ownerId
    );
}
