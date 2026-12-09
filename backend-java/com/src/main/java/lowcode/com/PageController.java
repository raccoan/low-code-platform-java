package lowcode.com;
import org.springframework.web.bind.annotation.GetMapping;
import  org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;
import java.util.Map;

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
}
