package lowcode.com;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Optional;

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
}
