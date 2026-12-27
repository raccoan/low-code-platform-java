package lowcode.com;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

// 数据库就绪检查：调用 MyBatis 探针验证应用实际连接的数据库。
@RestController
public class DatabaseController {

    private final DatabaseProbeMapper databaseProbeMapper;

    // Spring 创建 Controller 时，将 MyBatis 的 Mapper 代理传进来。
    public DatabaseController(DatabaseProbeMapper databaseProbeMapper) {
        this.databaseProbeMapper = databaseProbeMapper;
    }

    // 查询数据库名，沿用 /ready 原来的状态码和 JSON 字段。
    @GetMapping("/ready")
    public Map<String, Object> ready() {
        String database = databaseProbeMapper.selectDatabase();
        return Map.of("success", true, "database", database);
    }
}