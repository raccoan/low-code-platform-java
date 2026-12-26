package lowcode.com;

import org.apache.ibatis.annotations.*;

// 用户数据访问接口：按用户名查询账号记录，由 MyBatis 执行 SQL 并映射结果。
@Mapper
public interface UserMapper {
    // 将 Service 传入的用户名绑定到 SQL 参数，按构造器顺序读取 ID、用户名及密码哈希。
    @Select("""
            SELECT id,username,password_hash
            FROM lc_users
            WHERE username = #{username}
            """)
    @ConstructorArgs({
            @Arg(column = "id",javaType = Long.class),
            @Arg(column = "username",javaType = String.class),
            @Arg(column = "password_hash",javaType = String.class)
    })
    UserRow findByUsername(@Param("username") String username);

//    接收用户名和密码哈希，在用户表创建新用户
    @Insert("""
            INSERT INTO lc_users(username,password_hash)
            VALUES (#{username},#{passwordHash})
            """)
    int insertUser(
            @Param("username") String username,
            @Param("passwordHash")  String passwordHash
    );


    // 数据库查询结果，只在后端认证过程中使用。
    record UserRow(
            Long id,
            String username,
            String password_hash
    ){}

}
