package lowcode.com;

public record PageSavedEvent(String eventId, String pageId, int version) {
}