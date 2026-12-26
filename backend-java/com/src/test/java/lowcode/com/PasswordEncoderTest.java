package lowcode.com;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// 本地学习测试：验证 BCrypt 的密码哈希和匹配行为，并为手动添加测试账号提供哈希。
class PasswordEncoderTest {

    @Test
    void generatePasswordHash() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        // 仅使用本地演示密码生成哈希；测试不连接或修改 MySQL。
        String hash = encoder.encode("test123456");
        System.out.println(hash);
        // 正确密码可以通过匹配，错误密码无法通过匹配。
        assertTrue(encoder.matches("test123456", hash));
        assertFalse(encoder.matches("wrong-password", hash));
    }
}
