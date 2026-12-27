package lowcode.com;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

// 保存事件审计数据访问层：依靠数据库主键原子去重，避免重复消费写入。
@Repository
public class PageSavedAuditRepository {

    private final PageSavedAuditMapper auditMapper;

    // Spring 通过构造器注入 MyBatis 创建的 Mapper 代理。
    public PageSavedAuditRepository(PageSavedAuditMapper auditMapper) {
        this.auditMapper = auditMapper;
    }

    // 首次写入返回 true，同一个事件重复到达时返回 false。
    public boolean insertOnce(PageSavedEvent event) {
        try {
            return auditMapper.insert(event.eventId(), event.pageId(), event.version()) == 1;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }
}