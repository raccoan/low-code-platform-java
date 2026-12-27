package lowcode.com;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;
// Web 进程健康检查：验证 HTTP 服务可以响应，不需要读取数据库。
@RestController
public class HealthController {
    // 返回固定 JSON，便于启动后确认 HTTP 路由正常。
    @GetMapping("/health")
    public Map<String,Object> health(){
        return Map.of(
                "success",true,
                "message","低代码java后端运行中"
        );
    }

}
