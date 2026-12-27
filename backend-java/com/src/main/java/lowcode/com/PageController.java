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

// 页面 HTTP 接口：从请求与认证对象取参数，交给 PageService，再返回状态码及 JSON。

@RestController
@CrossOrigin(origins = "http://localhost:5173")
public class PageController {
    private final PageService pageService;
    // Spring 通过构造器注入页面业务服务。
    public PageController(PageService pageService){
        this.pageService = pageService;
    }
    // Vue 打开页面列表：从认证对象取得用户 ID，只查询自己的页面摘要。
    @GetMapping("/api/pages")
    public Map<String,Object> listPages(
            @AuthenticationPrincipal LoginUser user
    ){
        List<PageMeta> pages = pageService.listPages(user.getId());
        return Map.of("success",true,"data",pages);
    }

    // 打开指定页面：结合页面 ID 与登录用户 ID 查询完整画布，无权或不存在返回 404。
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

    // 创建页面：接收名称、描述和画布，以真实登录用户确定归属，成功返回 201。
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

    // 保存修改：传页面 ID、当前用户及预期版本，防止越权和旧版本覆盖。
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

    // 历史列表：从路径取页面 ID，从认证对象取用户 ID，返回所属页面的版本摘要。
    @GetMapping("/api/versions/page/{pageId}")
    public ResponseEntity<Map<String,Object>> listVersinos(
            @PathVariable("pageId") String pageId,
            @AuthenticationPrincipal LoginUser user
            ){
        Optional<List<VersionMeta>> versions = pageService.listVersions(pageId,user.getId());
        if (versions.isEmpty()){
            return ResponseEntity.status(404).body(Map.of("success",false,"message","页面不存在"));
        }
        return ResponseEntity.ok(Map.of("success",true,"data",versions.get()));

    }

    // 按认证用户及客户端打开的版本清理所属页面的旧历史，返回删除数量。
    @DeleteMapping("/api/versions/page/{pageId}")
    public ResponseEntity<Map<String, Object>> clearOlderVersions(
            @PathVariable("pageId") String pageId,
            @RequestParam(name = "expectedVersion", required = false)
            Integer expectedVersion,
            @AuthenticationPrincipal LoginUser user

    ) {
        try {
            int deleted = pageService.clearOlderVersions(pageId, expectedVersion,user.getId());
            return ResponseEntity.ok(Map.of("success", true, "data", deleted));
        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode())
                    .body(Map.of("success", false, "message", e.getReason()));
        }
    }

    // 查看历史画布：根据页面 ID、版本号和登录用户 ID 查询快照，供只读预览。
    @GetMapping("/api/versions/page/{pageId}/{version}")
    public ResponseEntity<Map<String,Object>> getVersionDetail(
            @PathVariable("pageId") String pageId,
            @PathVariable("version") int version,
            @AuthenticationPrincipal LoginUser user
    ){
        Optional<VersionDetail> detail = pageService.getVersionDetail(pageId,version,user.getId());
        if (detail.isEmpty()){
            return ResponseEntity.status(404).body(Map.of("success",false,"message","页面版本不存在"));
        }
        return ResponseEntity.ok(Map.of("success",true,"data",detail.get()));

    }


    // 恢复历史：目标版本来自路径、预期当前版本来自正文，登录身份用于校验归属。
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

    // 删除页面：使用路径 ID、查询参数中的预期版本号和当前用户，避免越权或误删新版。
    @DeleteMapping("/api/pages/{id}")
    public ResponseEntity<Map<String,Object>> deletePage(
            @PathVariable("id") String id,
            @RequestParam(name = "expectedVersion",required = false)
            Integer expectedVersion,@AuthenticationPrincipal LoginUser user
    ){
        try{
            pageService.deletePage(id,expectedVersion,user.getId());
            return ResponseEntity.ok(Map.of("success",true,"message","删除成功"));
        }catch(ResponseStatusException e){
            return ResponseEntity.status(e.getStatusCode()).body(Map.of("success",false,"message",e.getReason()));
        }

    }

    // 改名请求只接收一个 JSON 字段 name。
    public record RenamePageRequest(String name) {}

    // 改名：只提交新名称，用真实用户 ID 限定更新范围，处理重名与非法名称。
    @PatchMapping("/api/pages/{id}/name")
    public ResponseEntity<Map<String, Object>> renamePage(
            @PathVariable("id") String id,
            @RequestBody RenamePageRequest request,
            @AuthenticationPrincipal LoginUser user
    ) {
        try {
            String name = pageService.renamePage(id, request.name(),user.getId());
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
