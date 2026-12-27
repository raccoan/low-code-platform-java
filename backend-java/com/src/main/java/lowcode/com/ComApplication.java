package lowcode.com;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// Spring Boot 应用入口：扫描 lowcode.com 包下的 Bean 并启动内嵌 Web 服务。
@SpringBootApplication
public class ComApplication {

	// 将命令行参数交给 Spring，加载配置、创建容器并启动应用。
	public static void main(String[] args) {
		SpringApplication.run(ComApplication.class, args);
	}

}
