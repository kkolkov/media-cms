package com.cms.media.config;

import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.autoconfigure.cache.CacheProperties;
import org.springframework.boot.autoconfigure.cache.RedisCacheManagerBuilderCustomizer;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.cms.media.dto.ContentResponse;
import java.time.Duration;

@Configuration
public class CacheConfig implements CachingConfigurer {
    @Bean
    public RedisCacheManagerBuilderCustomizer contentCacheCustomizer(ObjectMapper mapper, CacheProperties properties) {
        var serializer = new Jackson2JsonRedisSerializer<>(mapper.copy(), ContentResponse.class);
        var configuration = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(properties.getRedis().getTimeToLive() == null
                        ? Duration.ZERO : properties.getRedis().getTimeToLive())
                .disableCachingNullValues()
                .computePrefixWith(name -> "media:v2:" + name + "::")
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(serializer));
        return builder -> builder.withCacheConfiguration("content", configuration);
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new LoggingCacheErrorHandler();
    }
}
