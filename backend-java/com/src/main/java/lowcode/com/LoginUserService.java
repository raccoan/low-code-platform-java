package lowcode.com;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

// 登录用户查询服务：将 MyBatis 查询结果转换为 Spring Security 所需的用户身份。
@Service
public class LoginUserService implements UserDetailsService {
    private final UserMapper userMapper;
    // Spring 注入 MyBatis 创建的 Mapper 代理，供认证时查询数据库。

    public LoginUserService(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    // Spring Security 将登录请求中的用户名交给此方法；密码验证由框架负责。
    public UserDetails loadUserByUsername(String username){
        UserMapper.UserRow row = userMapper.findByUsername(username);
        if (row == null){
            throw new UsernameNotFoundException("用户不存在");

        }

        return new LoginUser(
                row.id(),
                row.username(),
                row.password_hash()
        );
    }
}
