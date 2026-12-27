package lowcode.com;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.RequestEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

//接收前端HTTP请求,调用Service,并决定返回的状态码和JSON

@RestController
@CrossOrigin(origins = "http://localhost:5173")
public class PageController {
    private final PageService pageService;
    public PageController(PageService pageService){
        this.pageService = pageService;
    }
    @GetMapping("/api/pages")
    public Map<String,Object> listPages(
            @AuthenticationPrincipal LoginUser user
    ){
        List<PageMeta> pages = pageService.listPages(user.getId());
        return Map.of("success",true,"data",pages);
    }

    @GetMapping("/api/pages/{id}")
    public ResponseEntity<Map<String, Object>> getPage(
            @PathVariable("id") String id,
            @AuthenticationPrincipal LoginUser user
    ) {
        Optional<PageDetail> page =
                pageService.getPage(id, user.getId());

        if (page.isEmpty()) {
            return ResponseEntity.status(404)
                    .body(Map.of(
                            "success", false,
                            "message", "页面不存在"
                    ));
        }

        return ResponseEntity.ok(
                Map.of("success", true, "data", page.get())
        );
    }

    @PostMapping("/api/pages")
    public ResponseEntity<Map<String,Object>> createPage(
            @RequestBody PageCreateRequest request,
            @AuthenticationPrincipal LoginUser user
    ){
        try{
            PageDetail page = pageService.createPage(request,user.getId());
            return ResponseEntity.status(201).body(Map.of("success",true,"data",page));
        }catch (ResponseStatusException e){
            return ResponseEntity.status((e.getStatusCode())).body(Map.of("success",false,"message",e.getReason()));
        }
        catch (IllegalArgumentException e){
            return ResponseEntity.badRequest().body(Map.of("success",false,"message",e.getMessage()));
        }catch (DuplicateKeyException e){
            return ResponseEntity.status(409).body(Map.of("success",false,"message","页面名称已存在"));
        }

    }

    //前端页面点击保存修改 通过同一个页面id提交新画布
    @PutMapping("/api/pages/{id}")
    public ResponseEntity<Map<String,Object>> updatePage(
            @PathVariable("id") String id,
            @RequestBody PageUpdateRequest request,
            @AuthenticationPrincipal LoginUser user
    ){
        try{
            PageDetail page = pageService.updatePage(id,request,user.getId());
            return ResponseEntity.ok(Map.of("success",true,"data",page));
        }catch (ResponseStatusException e){
            return ResponseEntity.status(e.getStatusCode()).body(Map.of("success",false,"message",e.getReason()));
        }
    }

//    前端页面打开历史版本显示 把当前页面page_id放进URL
    @GetMapping("/api/versions/page/{pageId}")
    public ResponseEntity<Map<String,Object>> listVersinos(
            @PathVariable("pageId") String pageId
            ){
        Optional<List<VersionMeta>> versions = pageService.listVersions(pageId);
        if (versions.isEmpty()){
            return ResponseEntity.status(404).body(Map.of("success",false,"message","页面不存在"));
        }
        return ResponseEntity.ok(Map.of("success",true,"data",versions.get()));

    }

    // 按客户端打开的版本清理当前页面的旧历史，返回实际删除数量。
    @DeleteMapping("/api/versions/page/{pageId}")
    public ResponseEntity<Map<String, Object>> clearOlderVersions(
            @PathVariable("pageId") String pageId,
            @RequestParam(name = "expectedVersion", required = false) Integer expectedVersion
    ) {
        try {
            int deleted = pageService.clearOlderVersions(pageId, expectedVersion);
            return ResponseEntity.ok(Map.of("success", true, "data", deleted));
        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode())
                    .body(Map.of("success", false, "message", e.getReason()));
        }
    }

//    查看版本schema 获得前端页面传来的pageId和version 返回对应的快照
    @GetMapping("/api/versions/page/{pageId}/{version}")
    public ResponseEntity<Map<String,Object>> getVersionDetail(
            @PathVariable("pageId") String pageId,
            @PathVariable("version") int version
    ){
        Optional<VersionDetail> detail = pageService.getVersionDetail(pageId,version);
        if (detail.isEmpty()){
            return ResponseEntity.status(404).body(Map.of("success",false,"message","页面版本不存在"));
        }
        return ResponseEntity.ok(Map.of("success",true,"data",detail.get()));

    }


//    恢复历史版本 接收VUE请求
    @PostMapping("/api/versions/page/{pageId}/{version}/restore")
    public ResponseEntity<Map<String,Object>> restoreVersion(
            @PathVariable("pageId") String pageId,
            @PathVariable("version") int version,
            @RequestBody VersionRestoreRequest request,
            @AuthenticationPrincipal LoginUser user
    ){
        try{
            PageDetail page = pageService.restoreVersion(pageId,version,request,user.getId());
            return ResponseEntity.ok(Map.of("success",true,"data",page));
        } catch(ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode()).body(Map.of("success",false,"message",e.getReason()));
            }
        }

//        删除页面
    @DeleteMapping("/api/pages/{id}")
    public ResponseEntity<Map<String,Object>> deletePage(
            @PathVariable("id") String id,
            @RequestParam(name = "expectedVersion",required = false) Integer expectedVersion
    ){
        try{
            pageService.deletePage(id,expectedVersion);
            return ResponseEntity.ok(Map.of("success",true,"message","删除成功"));
        }catch(ResponseStatusException e){
            return ResponseEntity.status(e.getStatusCode()).body(Map.of("success",false,"message",e.getReason()));
        }

    }

    // 改名请求只接收一个 JSON 字段 name。
    public record RenamePageRequest(String name) {}

    @PatchMapping("/api/pages/{id}/name")
    public ResponseEntity<Map<String, Object>> renamePage(
            @PathVariable("id") String id,
            @RequestBody RenamePageRequest request
    ) {
        try {
            String name = pageService.renamePage(id, request.name());
            return ResponseEntity.ok(Map.of("success", true, "data", name));
        } catch (DuplicateKeyException e) {
            return ResponseEntity.status(409)
                    .body(Map.of("success", false, "message", "页面名称已存在"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "message", e.getMessage()));
        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode())
                    .body(Map.of("success", false, "message", e.getReason()));
        }
    }


}
