package lowcode.com;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

// 注册业务服务：校验用户输入、生成密码哈希、创建数据库用户。
@Service
public class RegistrationService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    public RegistrationService(
            UserMapper userMapper,
            PasswordEncoder passwordEncoder
    ) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
    }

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

        String passwordHash = passwordEncoder.encode(password);

        userMapper.insertUser(username, passwordHash);
    }
}