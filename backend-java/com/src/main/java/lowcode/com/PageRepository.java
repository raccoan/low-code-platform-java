package lowcode.com;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.time.ZoneOffset;
import java.time.LocalDateTime;

@Repository
public class PageRepository {
    private final JdbcTemplate jdbcTemplate;
    public PageRepository(JdbcTemplate jdbcTemplate){
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<PageMeta> findAll(){
        String sql = """
                SELECT id,name,description,created_at,updated_at,revision
                FROM lc_pages
                ORDER BY created_at DESC,id DESC
                """;
        return jdbcTemplate.query(sql,(row,rowNumber)->new PageMeta(
                row.getString("id"),
                row.getString("name"),
                row.getString("description"),
                row.getObject("created_at", LocalDateTime.class)
                        .toInstant(ZoneOffset.UTC).toString(),
                row.getObject("updated_at", LocalDateTime.class)
                        .toInstant(ZoneOffset.UTC).toString(),
                row.getInt("revision")

                ));
    }
}
