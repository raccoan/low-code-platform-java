package lowcode.com;
import org.springframework.stereotype.Service;
import java.util.List;
@Service
public class PageService {
    public List<PageMeta> listPages(){
        PageMeta sample = new PageMeta(
                "demo-page",
                "first lowcode platform",
                "to vertify vue can read java api",
                "2026-12-09T00:00:00Z",
                "2026-12-09T00:00:00Z",
                1
        );
        return List.of(sample);
    }
}
