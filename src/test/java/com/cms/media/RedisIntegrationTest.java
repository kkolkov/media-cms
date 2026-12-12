package com.cms.media;

import com.cms.media.dto.ContentRequest;
import com.cms.media.entity.ContentType;
import com.cms.media.repository.ContentRepository;
import com.cms.media.service.ContentService;
import com.cms.media.service.StatsService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
@DirtiesContext
@SpringBootTest(properties = {
        "spring.cache.type=redis", "spring.cache.redis.time-to-live=2s",
        "spring.data.redis.timeout=500ms", "spring.data.redis.connect-timeout=1s",
        "spring.datasource.url=jdbc:h2:mem:redis-integration;MODE=PostgreSQL;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class RedisIntegrationTest {
    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @Autowired ContentService content;
    @Autowired ContentRepository repository;
    @Autowired StatsService stats;
    @Autowired StringRedisTemplate redis;
    @Autowired ObjectMapper mapper;
    @Autowired MockMvc mvc;

    @BeforeEach
    void clearIsolatedRedis() {
        try (var connection = redis.getConnectionFactory().getConnection()) {
            connection.serverCommands().flushDb();
        }
        repository.deleteAll();
    }

    private ContentRequest article(String title) {
        return new ContentRequest(ContentType.ARTICLE, title, "Text", "Author",
                LocalDate.of(2026, 12, 12), null, null, null);
    }

    private String cacheKey(Long id) {
        return "media:v2:content::" + id;
    }

    @Test
    void jsonCacheRoundTripExpirationAndInvalidation() throws Exception {
        var requests = List.of(article("Article"),
                new ContentRequest(ContentType.VIDEO, "Video", null, null, null,
                        "https://example.com/video", 120, null),
                new ContentRequest(ContentType.PODCAST, "Podcast", null, null, null,
                        "https://example.com/audio", null, List.of("First", "Second")));
        for (var request : requests) {
            var created = content.create(request);
            assertEquals(created, content.get(created.id()));
            String json = redis.opsForValue().get(cacheKey(created.id()));
            assertNotNull(json);
            assertEquals(created.id().longValue(), mapper.readTree(json).get("id").asLong());
            assertEquals(created, content.get(created.id()));
            assertFalse(Boolean.TRUE.equals(redis.hasKey("content::" + created.id())));
        }
        var created = content.create(article("Cached"));
        String key = cacheKey(created.id());
        content.get(created.id());
        Long ttl = redis.getExpire(key, TimeUnit.MILLISECONDS);
        assertNotNull(ttl);
        assertTrue(ttl > 0 && ttl <= 2000);
        var entity = repository.findById(created.id()).orElseThrow();
        entity.setTitle("Changed directly in DB");
        repository.save(entity);
        assertEquals("Cached", content.get(created.id()).title());
        await().atMost(Duration.ofSeconds(5)).until(() -> !Boolean.TRUE.equals(redis.hasKey(key)));
        assertEquals("Changed directly in DB", content.get(created.id()).title());
        content.update(created.id(), article("Updated"));
        assertFalse(Boolean.TRUE.equals(redis.hasKey(key)));
        assertEquals("Updated", content.get(created.id()).title());
        redis.opsForValue().set(key, "broken JSON");
        assertEquals("Updated", content.get(created.id()).title());
        assertEquals("Updated", mapper.readTree(redis.opsForValue().get(key)).get("title").asText());
        content.delete(created.id());
        assertFalse(Boolean.TRUE.equals(redis.hasKey(key)));
        assertFalse(repository.existsById(created.id()));
    }

    @Test
    void countersRankingTtlAndDeletionUseRealRedis() {
        Long first = content.create(article("First")).id();
        Long second = content.create(article("Second")).id();
        assertEquals(1, stats.view(first));
        assertEquals(2, stats.view(first));
        assertEquals(1, stats.view(second));
        assertEquals(2, stats.views(first));
        var keys = redis.keys("top:*");
        assertNotNull(keys);
        assertFalse(keys.isEmpty());
        double total = 0;
        for (String key : keys) {
            Long ttl = redis.getExpire(key);
            assertNotNull(ttl);
            assertTrue(ttl > 0 && ttl <= 7200);
            Double score = redis.opsForZSet().score(key, first.toString());
            total += score == null ? 0 : score;
        }
        assertEquals(2.0, total);
        var expected = redis.opsForZSet().reverseRangeWithScores(
                "top:" + java.time.Instant.now().getEpochSecond() / 3600, 0, 9);
        assertEquals(expected.stream().map(v -> new com.cms.media.dto.Rank(
                Long.parseLong(v.getValue()), v.getScore().longValue())).toList(), stats.top());
        content.get(first);
        content.delete(first);
        assertFalse(Boolean.TRUE.equals(redis.hasKey("views:" + first)));
        assertFalse(Boolean.TRUE.equals(redis.hasKey(cacheKey(first))));
        assertTrue(stats.top().stream().noneMatch(rank -> rank.id().equals(first)));
    }

    @Test
    void unresponsiveRedisDoesNotBreakContentAndRecovers() throws Exception {
        Long id = content.create(article("Outage")).id();
        content.get(id);
        stats.view(id);
        var docker = REDIS.getDockerClient();
        docker.pauseContainerCmd(REDIS.getContainerId()).exec();
        try {
            assertTimeout(Duration.ofSeconds(8), () -> {
                mvc.perform(get("/api/content/" + id)).andExpect(status().isOk());
                mvc.perform(get("/api/content")).andExpect(status().isOk());
                mvc.perform(get("/api/stats/top")).andExpect(status().isServiceUnavailable());
                mvc.perform(post("/api/content/" + id + "/views")).andExpect(status().isServiceUnavailable());
                mvc.perform(get("/api/content/" + id + "/views")).andExpect(status().isServiceUnavailable());
            });
            mvc.perform(delete("/api/content/" + id).with(httpBasic("admin", "admin12345")))
                    .andExpect(status().isNoContent());
            assertFalse(repository.existsById(id));
        } finally {
            docker.unpauseContainerCmd(REDIS.getContainerId()).exec();
        }
        await().atMost(Duration.ofSeconds(15)).ignoreExceptions().untilAsserted(() -> {
            Long recovered = content.create(article("Recovered")).id();
            assertEquals(1, stats.view(recovered));
            assertEquals(1, stats.views(recovered));
            content.get(recovered);
            assertNotNull(redis.opsForValue().get(cacheKey(recovered)));
            mvc.perform(get("/api/stats/top")).andExpect(status().isOk());
        });
    }
}
