package lowcode.com;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

// 注册业务服务：校验用户输入、生成密码哈希、创建数据库用户。
@Service
public class RegistrationService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    // 注入用户 Mapper 和 BCrypt 密码处理器，供注册业务使用。
    public RegistrationService(
            UserMapper userMapper,
            PasswordEncoder passwordEncoder
    ) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
    }

    // 校验注册输入，哈希密码后写入用户表；重名由数据库唯一约束拒绝。
    public void register(String username, String password) {

        if (username == null ||
                !username.matches("[a-zA-Z0-9_]{3,64}")) {
            throw new IllegalArgumentException("用户名格式错误");
        }

        if (password == null ||
                password.length() < 8 ||
                password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("密码长度不符合要求");
        }

        // 明文密码仅用于本次生成哈希，交给 Mapper 的是哈希字符串。
        String passwordHash = passwordEncoder.encode(password);

        userMapper.insertUser(username, passwordHash);
    }
}