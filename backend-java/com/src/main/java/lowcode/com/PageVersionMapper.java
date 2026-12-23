package lowcode.com;

import org.apache.ibatis.annotations.*;

import java.time.LocalDateTime;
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
}
