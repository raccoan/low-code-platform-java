package lowcode.com;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;

//处理页面业务规则，用事务协调当前页面和历史版本的写入

@Service
public class PageService {
        private final PageRepository pageRepository;

        private final PageSchemaValidator schemaValidator;
        private final ApplicationEventPublisher eventPublisher;
        public PageService(
            PageRepository pageRepository,
            PageSchemaValidator schemaValidator,
            ApplicationEventPublisher eventPublisher) {
        this.pageRepository = pageRepository;
        this.schemaValidator = schemaValidator;
        this.eventPublisher = eventPublisher;
    }

    // Vue 打开页面列表时调用。缓存未命中时才执行下面的数据库查询。
    @Cacheable(cacheNames = "page-list", key = "#ownerId")
    public List<PageMeta> listPages(Long ownerId) {
        return pageRepository.findAll(ownerId);
    }

    public Optional<PageDetail> getPage(String id,Long ownerId) {
            return pageRepository.findOwnedById(id,ownerId);
        }


    // 创建和改名共用名称校验，保证规则一致。
    private String requirePageName(String value) {
        String name = value == null ? "" : value.strip();
        if (name.isEmpty() || name.length() > 128) {
            throw new IllegalArgumentException("页面名称需要在1~128个字符之间");
        }
        return name;
    }

    // 改名完成后清除页面列表缓存，使下次列表查询能读到新名称。
    @CacheEvict(cacheNames = "page-list", allEntries = true)
    @Transactional
    public String renamePage(String id, String requestedName) {
        String name = requirePageName(requestedName);
        int changed = pageRepository.renamePage(id, name, name.toLowerCase(Locale.ROOT));

        // 影响行数为 0 时，再区分「页面不存在」与「名称原本就一样」。
        if (changed == 0 && !pageRepository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "页面不存在");
        }
        return name;
    }


    @CacheEvict(cacheNames = "page-list", key = "#ownerId")
    @Transactional
    public PageDetail createPage(PageCreateRequest request,Long ownerId){
            String name = requirePageName(request.name());
            String description = request.description() == null?"":request.description();

        // 分别校验描述和画布，让前端能收到对应字段的报错。
            if (description.length() > 2000) {
                throw new IllegalArgumentException("页面描述不能超过 2000 个字符");
            }

        // 检验schema
            schemaValidator.validateDocument(request.schema());

            String pageId = UUID.randomUUID().toString().replace("-","");
            String nameKey = name.toLowerCase(Locale.ROOT);
            String schemaJson = request.schema().toString();

            pageRepository.insertPage(pageId,name,nameKey,description,schemaJson,ownerId);
            pageRepository.insertInitialVersion(pageId,schemaJson);

            return pageRepository.findById(pageId).orElseThrow(()->new IllegalStateException("新建后未找到页面"));
    }



    @CacheEvict(cacheNames = "page-list",key = "#ownerId")
    // 来源：Vue 点「保存修改」提交的请求。先校验版本号和新画布，再保存。
    @Transactional
    public PageDetail updatePage(String id, PageUpdateRequest request,Long ownerId) {
        int expectedVersion = requireExpectedVersion(request.expectedVersion());
        schemaValidator.validateDocument(request.schema());

        PageDetail saved = savePageRevision(id, expectedVersion, request.schema(),ownerId);

// 先交给 Spring，等数据库事务提交后再发给 RabbitMQ。
        eventPublisher.publishEvent(new PageSavedEvent(
                UUID.randomUUID().toString(),
                saved.id(),
                saved.version()
        ));

        return saved;
    }

    // 保存修改和恢复历史都需要一个有效的版本号，集中在这里检查。
    private int requireExpectedVersion(Integer expectedVersion) {
        if (expectedVersion == null || expectedVersion < 1) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "请提供有效的版本号");
        }
        return expectedVersion;
    }

    // 接收已确认的版本号和要保存的画布。成功后把新版本详情交回调用方。

    private PageDetail savePageRevision(
            String id,
            int expectedVersion,
            JsonNode schema,
            Long ownerId
    ) {
        if (schema == null || !schema.isArray()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "画布 schema 必须是数组"
            );
        }

        String schemaJson = schema.toString();

        // 同时校验页面 ID、版本号、用户归属。
        int changed = pageRepository.updateSchemaIFVersionMatches(
                id, expectedVersion, schemaJson, ownerId
        );

        if (changed == 0) {
            if (pageRepository.findOwnedById(id, ownerId).isEmpty()) {
                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "页面不存在"
                );
            }

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "页面已被修改，请重新加载后保存"
            );
        }

        pageRepository.insertVersion(
                id, expectedVersion + 1, schemaJson
        );

        return pageRepository.findOwnedById(id, ownerId)
                .orElseThrow(() ->
                        new IllegalStateException("保存后未找到页面"));
    }

    // 在同一事务中锁定页面、核对版本，再清理旧快照。
    @Transactional
    public int clearOlderVersions(String pageId, Integer expectedVersion) {
        int expected = requireExpectedVersion(expectedVersion);
        Integer current = pageRepository.lockCurrentVersion(pageId);
        if (current == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "页面不存在");
        }
        if (current != expected) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "页面版本已变化，请重新打开页面后再清理");
        }
        return pageRepository.deleteOlderVersions(pageId, current);
    }

    public Optional<List<VersionMeta>> listVersions(String pageId){
            if (!pageRepository.existsById(pageId)){
                return Optional.empty();
            }
            return Optional.of(pageRepository.findVersionByPageId(pageId));
    }

//    针对查看版本schema 将pageId和版本号交给reposity查询 将结果返回controller
    public Optional<VersionDetail> getVersionDetail(String pageId,int version){
            return pageRepository.findVersionDetail(pageId,version);
    }

//    前端页面点击恢复版本 读取历史指定画布 并保存为最新的当前版本


    @Transactional
    @CacheEvict(cacheNames = "page-list", key = "#ownerId")
    public PageDetail restoreVersion(
            String pageId,
            int version,
            VersionRestoreRequest request,
            Long ownerId
    ) {
        // 确认页面归属，并锁定页面记录。
        if (pageRepository.lockOwnedCurrentVersion(
                pageId, ownerId) == null) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "页面版本不存在"
            );
        }

        VersionDetail snapshot =
                pageRepository.findVersionDetail(pageId, version)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "页面版本不存在"
                        ));

        int expectedVersion =
                requireExpectedVersion(request.expectedVersion());

        return savePageRevision(
                pageId, expectedVersion, snapshot.schema(), ownerId
        );
    }

    @CacheEvict(cacheNames = "page-list", allEntries = true)
//    删除页面
    public void deletePage(String pageId,Integer expectedVersion){
            if (expectedVersion==null || expectedVersion<1){
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"请提供有效版本号");
            }
            int deleted = pageRepository.deleteIFVersionMatches(pageId,expectedVersion);
            if (deleted==1){
                return;
            }
            if (pageRepository.findById(pageId).isEmpty()){
                throw new ResponseStatusException(HttpStatus.NOT_FOUND,"页面不存在");
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT,"页面已被修改，请刷新后删除");
    }



}
