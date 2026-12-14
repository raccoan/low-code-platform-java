package lowcode.com;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;

@RestController
public class DatabaseController {
    private final JdbcTemplate jdbcTemplate;
    public DatabaseController(JdbcTemplate jdbcTemplate){
        this.jdbcTemplate = jdbcTemplate;

    }
    @GetMapping("/ready")
    public Map<String,Object> ready(){
        String database  = jdbcTemplate.queryForObject("SELECT DATABASE()",String.class);
        return Map.of("success",true,"database",database);
    }
}
