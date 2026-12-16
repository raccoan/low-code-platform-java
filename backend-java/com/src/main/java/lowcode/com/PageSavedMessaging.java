package lowcode.com;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Component
public class PageSavedMessaging {

    private static final String QUEUE = "lowcode.page.saved";
    private static final Logger log = LoggerFactory.getLogger(PageSavedMessaging.class);

    private final RabbitTemplate rabbitTemplate;
    private final JsonMapper jsonMapper;

    public PageSavedMessaging(RabbitTemplate rabbitTemplate, JsonMapper jsonMapper) {
        this.rabbitTemplate = rabbitTemplate;
        this.jsonMapper = jsonMapper;
    }

    @Bean
    public Queue pageSavedQueue() {
        // 声明保存事件的队列。true 表示队列是持久化的。
        return new Queue(QUEUE, true);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publish(PageSavedEvent event) {
        try {
            String body = jsonMapper.writeValueAsString(event);
            rabbitTemplate.convertAndSend("", QUEUE, body);
        } catch (AmqpException | JacksonException e) {
            // 页面事务已提交。发送失败时记录这条事件，供后续排查。
            log.error("页面保存事件发送失败，eventId={}", event.eventId(), e);
        }
    }

    @RabbitListener(queues = QUEUE)
    public void consume(String body) {
        PageSavedEvent event = jsonMapper.readValue(body, PageSavedEvent.class);
        log.info("收到页面保存事件：eventId={} pageId={} version={}",
                event.eventId(), event.pageId(), event.version());
    }
}