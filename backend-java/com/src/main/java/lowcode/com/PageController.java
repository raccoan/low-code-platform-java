package lowcode.com;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;

//接收前端请求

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

    @PostMapping("/api/pages")
    public ResponseEntity<Map<String,Object>> createPage(@RequestBody PageCreateRequest request){
        try{
            PageDetail page = pageService.createPage(request);
            return ResponseEntity.status(201).body(Map.of("success",true,"data",page));
        }catch (IllegalArgumentException e){
            return ResponseEntity.badRequest().body(Map.of("success",false,"message",e.getMessage()));
        }catch (DuplicateKeyException e){
            return ResponseEntity.status(409).body(Map.of("success",false,"message","页面名称已存在"));
        }

    }
}
