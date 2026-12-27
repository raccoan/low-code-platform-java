package lowcode.com;

// 保存成功的事件数据：eventId 负责消费幂等，pageId/ version 标识新保存的版本。
public record PageSavedEvent(String eventId, String pageId, int version) {
}