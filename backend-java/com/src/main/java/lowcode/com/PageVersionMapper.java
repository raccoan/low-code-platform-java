package lowcode.com;

import org.apache.ibatis.annotations.*;

import java.time.LocalDateTime;
import java.util.List;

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

}
