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

// 页面业务层：处理输入校验、归属、版本冲突、事务、缓存清理及保存事件。

@Service
public class PageService {
        private final PageRepository pageRepository;

        private final PageSchemaValidator schemaValidator;
        private final ApplicationEventPublisher eventPublisher;
        // 注入数据库仓库、画布校验器和事件发布器，供各业务方法调用。
        public PageService(
            PageRepository pageRepository,
            PageSchemaValidator schemaValidator,
            ApplicationEventPublisher eventPublisher) {
        this.pageRepository = pageRepository;
        this.schemaValidator = schemaValidator;
        this.eventPublisher = eventPublisher;
    }

    // 按用户 ID 缓存页面列表，缓存未命中时查询该用户的数据库记录。
    @Cacheable(cacheNames = "page-list", key = "#ownerId")
    public List<PageMeta> listPages(Long ownerId) {
        return pageRepository.findAll(ownerId);
    }

    // 根据页面 ID 和所属用户查询完整画布，空结果由 Controller 返回 404。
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

    // 校验名称，只修改当前用户拥有的页面；成功后清除该用户的列表缓存。
    @CacheEvict(cacheNames = "page-list", key = "#ownerId")
    @Transactional
    public String renamePage(
            String id,
            String requestedName,
            Long ownerId
    ) {
        String name = requirePageName(requestedName);

        // 规范化名称供数据库重名约束使用，更新条件同时匹配 ownerId。
        int changed = pageRepository.renamePage(
                id,
                name,
                name.toLowerCase(Locale.ROOT),
                ownerId
        );

        // 同名可能没有改变字段；仅在所属页面不存在时返回 404。
        if (changed == 0 &&
                !pageRepository.existsOwnedById(id, ownerId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "页面不存在"
            );
        }

        return name;
    }


    @CacheEvict(cacheNames = "page-list", key = "#ownerId")
    @Transactional
    // 新建所属页面与 v1 历史快照，两次写入在同一事务中。
    public PageDetail createPage(PageCreateRequest request,Long ownerId){
            String name = requirePageName(request.name());
            String nameKey = name.toLowerCase(Locale.ROOT);
            String description = request.description() == null?"":request.description();

        // 分别校验描述和画布，让前端能收到对应字段的报错。
            if (description.length() > 2000) {
                throw new IllegalArgumentException("页面描述不能超过 2000 个字符");
            }

        // 检验schema
            schemaValidator.validateDocument(request.schema());

            // 后端生成页面 ID，并准备名称规范值和可存入 MySQL 的 JSON 文本。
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

    // 保存修改与历史恢复共用：匹配 ID、版本、用户归属，更新画布并生成新历史。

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

        // 按所属用户区分无权/不存在（404）和自己页面的版本冲突（409）。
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

        // 当前页更新成功后，同一事务写入下一版本快照。
        pageRepository.insertVersion(
                id, expectedVersion + 1, schemaJson
        );

        return pageRepository.findOwnedById(id, ownerId)
                .orElseThrow(() ->
                        new IllegalStateException("保存后未找到页面"));
    }

    // 在同一事务中锁定所属页面、核对当前版本，再清理旧快照。
    @Transactional
    public int clearOlderVersions(String pageId, Integer expectedVersion,Long ownerId) {
        int expected = requireExpectedVersion(expectedVersion);
        Integer current = pageRepository.lockOwnedCurrentVersion(pageId,ownerId);
        if (current == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "页面不存在");
        }
        if (current != expected) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "页面版本已变化，请重新打开页面后再清理");
        }
        return pageRepository.deleteOlderVersions(pageId, current,ownerId);
    }

    // 先检查页面归属，再取历史摘要；Optional 区分无权/不存在与空历史列表。
    public Optional<List<VersionMeta>> listVersions(String pageId,Long ownerId) {
            if (!pageRepository.existsOwnedById(pageId,ownerId)){
                return Optional.empty();
            }
            return Optional.of(pageRepository.findVersionByPageId(pageId,ownerId));
    }

    // 按页面 ID、版本号和用户 ID 查询所属快照，返回元数据及画布。
    public Optional<VersionDetail> getVersionDetail(String pageId,int version,Long ownerId) {
            return pageRepository.findVersionDetail(pageId,version,ownerId);
    }

    // 恢复旧画布：先锁定所属当前页，再读历史快照并追加为新的当前版本。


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
                pageRepository.findVersionDetail(pageId, version,ownerId)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "页面版本不存在"
                        ));

        int expectedVersion =
                requireExpectedVersion(request.expectedVersion());

        return savePageRevision(
                pageId, expectedVersion, snapshot.schema(), ownerId
        );
    }

    // 删除页面：校验用户归属和预期版本，数据库外键级联清理历史。

    @CacheEvict(cacheNames = "page-list", key = "#ownerId")
    public void deletePage(
            String pageId,
            Integer expectedVersion,
            Long ownerId
    ) {
        int expected = requireExpectedVersion(expectedVersion);

        int deleted = pageRepository.deleteIFVersionMatches(
                pageId, expected, ownerId
        );

        if (deleted == 1) {
            return;
        }

        if (!pageRepository.existsOwnedById(pageId, ownerId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "页面不存在"
            );
        }

        throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "页面已被修改，请刷新后删除"
        );
    }




}
