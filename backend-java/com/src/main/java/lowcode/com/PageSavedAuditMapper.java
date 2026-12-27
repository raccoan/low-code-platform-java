package lowcode.com;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

// 消费审计 SQL：将已处理的事件标识和页面版本写入审计表。
@Mapper
public interface PageSavedAuditMapper {

    // 写入一条保存事件审计。received_at 由 MySQL 生成，返回插入行数。
    @Insert("""
            INSERT INTO lc_page_saved_audit (event_id, page_id, version, received_at)
            VALUES (#{eventId}, #{pageId}, #{version}, UTC_TIMESTAMP())
            """)
    int insert(
            @Param("eventId") String eventId,
            @Param("pageId") String pageId,
            @Param("version") int version
    );
}