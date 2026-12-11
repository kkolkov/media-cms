package com.cms.media.config;

import com.cms.media.dto.ContentResponse;
import com.cms.media.entity.ContentType;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.cache.CacheProperties;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.SerializationException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class CacheConfigTest {
    @Test
    void cacheUsesVersionedJsonAndPreservesAllContentTypes() throws Exception {
        var mapper = JsonMapper.builder().addModule(new JavaTimeModule()).build();
        var properties = new CacheProperties();
        properties.getRedis().setTimeToLive(Duration.ofSeconds(60));
        var builder = RedisCacheManager.builder(mock(RedisConnectionFactory.class));
        new CacheConfig().contentCacheCustomizer(mapper, properties).customize(builder);
        var manager = builder.build();
        manager.afterPropertiesSet();
        var config = manager.getCacheConfigurations().get("content");
        assertEquals("media:v2:content::", config.getKeyPrefixFor("content"));
        assertEquals(Duration.ofSeconds(60), config.getTtl());
        var pair = config.getValueSerializationPair();
        var values = List.of(
                new ContentResponse(1L, ContentType.ARTICLE, "Article", "Text", "Author",
                        LocalDate.of(2026, 12, 11), null, null, List.of()),
                new ContentResponse(2L, ContentType.VIDEO, "Video", null, null,
                        null, "https://example.com/video", 120, List.of()),
                new ContentResponse(3L, ContentType.PODCAST, "Podcast", null, null,
                        null, "https://example.com/audio", null, List.of("First", "Second")));
        for (var value : values) {
            var bytes = pair.write(value);
            String json = StandardCharsets.UTF_8.decode(bytes.duplicate()).toString();
            assertEquals(value.id().longValue(), mapper.readTree(json).get("id").asLong());
            assertFalse(json.contains("@class"));
            assertEquals(value, pair.read(bytes));
        }
        assertThrows(SerializationException.class,
                () -> pair.read(ByteBuffer.wrap(new byte[]{(byte) 0xac, (byte) 0xed, 0, 5})));
    }

    @Test
    void responseCopiesEpisodes() {
        var episodes = new ArrayList<>(List.of("First"));
        var response = new ContentResponse(1L, ContentType.PODCAST, "Podcast", null, null,
                null, "https://example.com/audio", null, episodes);
        episodes.add("Second");
        assertEquals(List.of("First"), response.episodes());
        assertThrows(UnsupportedOperationException.class, () -> response.episodes().add("Third"));
    }
}
