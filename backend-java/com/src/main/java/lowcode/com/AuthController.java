package lowcode.com;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;

import java.util.Map;

// 认证接口：接收注册请求、返回当前身份和 CSRF Token；登录与退出交给安全过滤器。
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final RegistrationService registrationService;
    // 注入注册业务服务，将注册校验和数据库写入交给 Service。
    public AuthController(RegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    // Security 从当前请求的 Session 恢复认证信息，通过注解注入 LoginUser。
    @GetMapping("/me")
    public Map<String, Object> me(
            @AuthenticationPrincipal LoginUser user
    ) {
        return Map.of(
                "success", true,
                "data", Map.of(
                        "id", user.getId(),
                        "username", user.getUsername()
                )
        );
    }

    // 返回当前会话的 CSRF Token 及请求头名称，前端提交表单时使用。
    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of(
                "headerName", token.getHeaderName(),
                "token", token.getToken()
        );
    }

//    接收前端注册请求中的JSON字段
    public record RegisterRequest (String username,String password){}

//    接收注册请求 调用注册业务服务并返回处理结果
    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(
            @RequestBody RegisterRequest request
    ) {
        try {
            registrationService.register(
                    request.username(),
                    request.password()
            );

            return ResponseEntity.status(201)
                    .body(Map.of("success", true));

        } catch (IllegalArgumentException e) {

            return ResponseEntity.badRequest()
                    .body(Map.of(
                            "success", false,
                            "message", e.getMessage()
                    ));

        } catch (DuplicateKeyException e) {

            return ResponseEntity.status(409)
                    .body(Map.of(
                            "success", false,
                            "message", "用户名已存在"
                    ));
        }
    }

}

