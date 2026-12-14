package lowcode.com;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class PageService {
        private final PageRepository pageRepository;
        public PageService(PageRepository pageRepository){
            this.pageRepository = pageRepository;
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
            if (description.length()>2000 || !request.schema().isArray()){
                throw new IllegalArgumentException("画布schema必须是数组");
            }
            String pageId = UUID.randomUUID().toString().replace("-","");
            String nameKey = name.toLowerCase(Locale.ROOT);
            String schemaJson = request.schema().toString();

            pageRepository.insertPage(pageId,name,nameKey,description,schemaJson);
            pageRepository.insertInitialVersion(pageId,schemaJson);

            return pageRepository.findById(pageId).orElseThrow(()->new IllegalStateException("新建后未找到页面"));
    }


}
