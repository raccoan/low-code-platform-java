package lowcode.com;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

// 由 MyBatis 注册为 Mapper，供 Spring 构造器注入。
@Mapper
public interface DatabaseProbeMapper {

    // 查询当前 MySQL 连接选中的数据库名，直接返回这一列字符串。
    @Select("SELECT DATABASE()")
    String selectDatabase();
}