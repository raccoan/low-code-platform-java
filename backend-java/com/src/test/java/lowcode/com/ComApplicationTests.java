package lowcode.com;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// 启动完整 Spring Boot 上下文，检查 Bean 和配置能否正常装配。
@SpringBootTest
class ComApplicationTests {

	@Test
	// 上下文加载成功即可通过，无需额外断言。
	void contextLoads() {
	}

}
