package lowcode.com;

import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;
import java.util.Map;

// 页面列表 Redis 缓存配置：定义过期、JSON 读写及 Redis 故障时的处理行为。
@Configuration
// 对当前 Controller → Service 调用，缓存操作包在数据库事务外面。
@EnableCaching(order = Ordered.HIGHEST_PRECEDENCE)
public class PageCacheConfig implements CachingConfigurer {

    // 创建 page-list 缓存管理器，统一配置 30 秒 TTL 及 PageMeta 列表的序列化。
    @Bean
    public RedisCacheManager pageCacheManager(RedisConnectionFactory connectionFactory) {
        var mapper = new JsonMapper();

        // 告诉 Jackson：从 Redis 读回的是一个列表，每一项都是 PageMeta。
        var listType = mapper.getTypeFactory()
                .constructCollectionType(List.class, PageMeta.class);
        var serializer = new JacksonJsonRedisSerializer<List<PageMeta>>(mapper, listType);

        var pageListConfig = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofSeconds(30))
                .disableCachingNullValues()
                .serializeValuesWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(serializer));

        return RedisCacheManager.builder(connectionFactory)
                .withInitialCacheConfigurations(Map.of("page-list", pageListConfig))
                .disableCreateOnMissingCache()
                .build();
    }

    // 缓存读写异常时记录日志，避免临时 Redis 故障阻断页面业务。
    @Override
    public CacheErrorHandler errorHandler() {
        // Redis 暂时不可用时记录错误，页面读取仍可回查 MySQL。
        return new LoggingCacheErrorHandler(true);
    }
}