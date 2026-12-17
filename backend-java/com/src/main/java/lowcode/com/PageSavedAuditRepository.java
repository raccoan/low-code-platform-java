package lowcode.com;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class PageSavedAuditRepository {

    private final JdbcTemplate jdbcTemplate;

    public PageSavedAuditRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // 接收 RabbitMQ 消费者解析出的事件。首次写入返回 true，主键重复返回 false。
    public boolean insertOnce(PageSavedEvent event) {
        try {
            return jdbcTemplate.update("""
                    INSERT INTO lc_page_saved_audit (event_id, page_id, version, received_at)
                    VALUES (?, ?, ?, UTC_TIMESTAMP())
                    """, event.eventId(), event.pageId(), event.version()) == 1;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }
}