package lowcode.com;
import org.springframework.stereotype.Service;
import java.util.List;
@Service
public class PageService {
        private final PageRepository pageRepository;
        public PageService(PageRepository pageRepository){
            this.pageRepository = pageRepository;
        }
        public List<PageMeta> listPages(){
            return pageRepository.findAll();
        }
}
