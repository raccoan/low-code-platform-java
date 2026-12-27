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
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.boot.amqp.autoconfigure.RabbitListenerRetrySettingsCustomizer;
import java.util.List;

// RabbitMQ 保存事件组件：事务提交后发布，消费时持久化审计，并配置死信与重试。
@Component
public class PageSavedMessaging {

    private static final String QUEUE = "lowcode.page.saved";
    private static final Logger log = LoggerFactory.getLogger(PageSavedMessaging.class);

    private final RabbitTemplate rabbitTemplate;
    private final JsonMapper jsonMapper;

    private final PageSavedAuditRepository auditRepository;

    // 注入 RabbitMQ 发送器、JSON 编解码器及消费审计仓库。
    public PageSavedMessaging(
            RabbitTemplate rabbitTemplate,
            JsonMapper jsonMapper,
            PageSavedAuditRepository auditRepository) {
        this.rabbitTemplate = rabbitTemplate;
        this.jsonMapper = jsonMapper;
        this.auditRepository = auditRepository;
    }

    // 声明持久化主队列，接收成功保存页面的事件。
    @Bean
    public Queue pageSavedQueue() {
        // 声明保存事件的队列。true 表示队列是持久化的。
        return new Queue(QUEUE, true);
    }

    // 声明死信交换机、队列与绑定，让无法成功消费的消息可留存排查。
    @Bean
    public Declarables pageSavedDeadLetters() {
        // 保存事件消费失败后，由这个交换机按路由键转发。
        var exchange = new DirectExchange("lowcode.dlx");

        // 保存失败消息，方便之后查看正文和失败原因。
        var queue = new Queue("lowcode.page.saved.dlq", true);

        // 路由键匹配时，RabbitMQ 把消息送进这张死信队列。
        var binding = BindingBuilder.bind(queue)
                .to(exchange)
                .with("lowcode.page.saved.dlq");

        return new Declarables(exchange, queue, binding);
    }

    // 在默认重试策略中排除无法通过重试修复的 JSON 解析异常。
    @Bean
    public RabbitListenerRetrySettingsCustomizer pageSavedRetryPolicy() {
        // JSON 解析错误是消息本身的问题，重复处理也不会成功。
        return settings -> settings.setExceptionExcludes(
                List.of(JacksonException.class));
    }

    // 数据库事务提交后将 PageSavedEvent 序列化并投递，事务回滚时不发送。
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

    // 监听主队列，解析消息并执行消费审计，同一 eventId 重复投递时跳过。
    @RabbitListener(queues = QUEUE)
    public void consume(
            String body,
            @Header(name = AmqpHeaders.MESSAGE_ID, required = false) String messageId) {
        // 先记下一次处理尝试。即使下面解析 JSON 失败，也能数到这次。
        log.info("开始处理页面保存消息，messageId={}", messageId);

        PageSavedEvent event = jsonMapper.readValue(body, PageSavedEvent.class);

        // 在数据库里记下这次消费；同一个 eventId 已存在时，直接结束这次处理。
        if (!auditRepository.insertOnce(event)) {
            log.info("跳过重复页面保存事件，eventId={}", event.eventId());
            return;
        }

        log.info("收到页面保存事件：eventId={} pageId={} version={}",
                event.eventId(), event.pageId(), event.version());
    }
}