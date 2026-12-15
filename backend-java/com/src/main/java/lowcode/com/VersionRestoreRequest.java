package lowcode.com;

//前端页面点击恢复版本时发送的JSON正文
//记录当前用户看到的版本
public record VersionRestoreRequest(
        Integer expectedVersion
) {
}
