package com.cms.media;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class RedisFailureTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @MockitoBean CacheManager cacheManager;
    @MockitoBean StringRedisTemplate redis;
    Cache cache;
    private final String article = """
            {"type":"ARTICLE","title":"Redis outage","text":"Hello","author":"Ivan","publicationDate":"2026-11-24"}
            """;

    @BeforeEach
    void redisDown() {
        cache = mock(Cache.class);
        when(cache.getName()).thenReturn("content");
        when(cacheManager.getCache("content")).thenReturn(cache);
        var failure = new RedisConnectionFailureException("Redis offline");
        when(cache.get(any())).thenThrow(failure);
        doThrow(failure).when(cache).put(any(), any());
        doThrow(failure).when(cache).evict(any());
        when(redis.opsForValue()).thenThrow(failure);
        when(redis.opsForZSet()).thenThrow(failure);
        when(redis.delete(anyString())).thenThrow(failure);
    }

    @Test
    void corruptCacheFallsBackToDatabase() throws Exception {
        doThrow(
                new org.springframework.data.redis.serializer.SerializationException("Invalid cached JSON")).when(cache).get(any());
        String result = mvc.perform(post("/api/content").with(httpBasic("admin", "admin12345"))
                        .contentType(MediaType.APPLICATION_JSON).content(article))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = mapper.readTree(result).get("id").asLong();
        mvc.perform(get("/api/content/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Redis outage"));
    }

    @Test
    void contentRemainsAvailableWhileStatisticsReportUnavailable() throws Exception {
        String result = mvc.perform(post("/api/content").with(httpBasic("admin", "admin12345"))
                        .contentType(MediaType.APPLICATION_JSON).content(article))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = mapper.readTree(result).get("id").asLong();
        String path = "/api/content/" + id;
        mvc.perform(get(path)).andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Redis outage"));
        verify(cache).put(eq(id), any());
        mvc.perform(get("/api/content")).andExpect(status().isOk());
        mvc.perform(post(path + "/views")).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("Statistics are temporarily unavailable"));
        mvc.perform(get(path + "/views")).andExpect(status().isServiceUnavailable());
        mvc.perform(get("/api/stats/top")).andExpect(status().isServiceUnavailable());
        mvc.perform(put(path).with(httpBasic("admin", "admin12345"))
                        .contentType(MediaType.APPLICATION_JSON).content(article.replace("Redis outage", "Updated")))
                .andExpect(status().isOk());
        mvc.perform(get(path)).andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Updated"));
        mvc.perform(delete(path).with(httpBasic("admin", "admin12345"))).andExpect(status().isNoContent());
        mvc.perform(get(path)).andExpect(status().isNotFound());
    }
}
