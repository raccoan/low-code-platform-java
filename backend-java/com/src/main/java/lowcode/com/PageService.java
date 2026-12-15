package lowcode.com;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

//处理页面业务规则，用事务协调当前页面和历史版本的写入

@Service
public class PageService {
        private final PageRepository pageRepository;

        private final PageSchemaValidator schemaValidator;
        public PageService(PageRepository pageRepository,PageSchemaValidator schemaValidator ){

            this.pageRepository = pageRepository;
            this.schemaValidator = schemaValidator;
        }
        public List<PageMeta> listPages(){
            return pageRepository.findAll();
        }
        public Optional<PageDetail> getPage(String id){
            return pageRepository.findById(id);
        }

    @Transactional
    public PageDetail createPage(PageCreateRequest request){
            String name = request.name() == null? "" :request.name().strip();
            String description = request.description() == null?"":request.description();
            if (name.isEmpty() || name.length() > 128){
               throw new IllegalArgumentException("页面名称需要在1~128个字符之间");
            }
        // 分别校验描述和画布，让前端能收到对应字段的报错。
            if (description.length() > 2000) {
                throw new IllegalArgumentException("页面描述不能超过 2000 个字符");
            }

        // 检验schema
            schemaValidator.validateRootComponents(request.schema());

            String pageId = UUID.randomUUID().toString().replace("-","");
            String nameKey = name.toLowerCase(Locale.ROOT);
            String schemaJson = request.schema().toString();

            pageRepository.insertPage(pageId,name,nameKey,description,schemaJson);
            pageRepository.insertInitialVersion(pageId,schemaJson);

            return pageRepository.findById(pageId).orElseThrow(()->new IllegalStateException("新建后未找到页面"));
    }


    @Transactional
    public PageDetail updatePage(String id,PageUpdateRequest request){
            Integer expectedVersion = request.expectedVersion();
            if (expectedVersion == null || expectedVersion<1){
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"请提供有效的版本号");
            }
            if (request.schema() == null || !request.schema().isArray()){
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"画布schema必须是数组");
            }

            String schemaJson = request.schema().toString();
            int changed = pageRepository.updateSchemaIFVersionMatches(id,expectedVersion,schemaJson);
            if (changed==0){
                if (pageRepository.findById(id).isEmpty()){
                    throw new ResponseStatusException(HttpStatus.NOT_FOUND,"页面不存在");
                }
                throw new ResponseStatusException(HttpStatus.CONFLICT,"页面已被修改，请重新加载后保存");
            }
            pageRepository.insertVersion(id,expectedVersion+1,schemaJson);
            return pageRepository.findById(id).orElseThrow(()->new IllegalStateException("保存后未找到页面"));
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
    public PageDetail restoreVersion(String pageId,int version,VersionRestoreRequest request){
            VersionDetail snapshot = pageRepository.findVersionDetail(pageId,version).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"页面版本不存在"));
            PageUpdateRequest update = new PageUpdateRequest(snapshot.schema(),request.expectedVersion());
            return updatePage(pageId,update);

    }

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
