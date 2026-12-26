package lowcode.com;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.List;

// 登录身份对象：继承框架的用户名、密码哈希和角色，并额外保存数据库用户 ID。
public class LoginUser extends User {
    private final Long id;

    // 调用父类构造方法保存认证信息，当前所有账号拥有普通用户角色。
    public LoginUser(Long id,String username,String passwordHash) {
        super(
                username,
                passwordHash,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
        this.id = id;

    }

    // 获取数据库用户 ID，后续页面归属检查将使用此值。
    public Long getId() {
        return id;
    }
}
