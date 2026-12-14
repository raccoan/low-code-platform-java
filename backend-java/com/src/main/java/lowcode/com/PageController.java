package lowcode.com;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import  org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@CrossOrigin(origins = "http://localhost:5173")
public class PageController {
    private final PageService pageService;
    public PageController(PageService pageService){
        this.pageService = pageService;
    }
    @GetMapping("/api/pages")
    public Map<String,Object> listPages(){
        List<PageMeta> pages = pageService.listPages();
        return Map.of("success",true,"data",pages);
    }

    @GetMapping("/api/pages/{id}")
    public ResponseEntity<Map<String,Object>> getPage(@PathVariable("id") String id) {
        Optional<PageDetail> page = pageService.getPage(id);
        if (page.isEmpty()){
            return ResponseEntity.status(404).body(Map.of("success",false,"message","页面不存在"));
        }
        return ResponseEntity.ok(Map.of("success",true,"data",page.get()));
    }
}
