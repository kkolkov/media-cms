package com.cms.media.service;

import com.cms.media.dto.Rank;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.*;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class StatsServiceTest {
    StringRedisTemplate redis = mock(StringRedisTemplate.class);
    ValueOperations<String, String> values = mock(ValueOperations.class);
    ZSetOperations<String, String> ranks = mock(ZSetOperations.class);
    StatsService service = new StatsService(redis);

    @BeforeEach
    void setup() {
        when(redis.opsForValue()).thenReturn(values);
        when(redis.opsForZSet()).thenReturn(ranks);
    }

    @Test
    void countsViewsAndUpdatesRanking() {
        when(values.increment("views:1")).thenReturn(5L);
        assertEquals(5, service.view(1L));
        verify(ranks).incrementScore(startsWith("top:"), eq("1"), eq(1.0));
        verify(redis).expire(startsWith("top:"), eq(Duration.ofHours(2)));
        when(values.get("views:1")).thenReturn("5");
        assertEquals(5, service.views(1L));
        assertEquals(0, service.views(2L));
        assertEquals(0, service.view(2L));
    }

    @Test
    void returnsRankingInRedisOrder() {
        var entries = new LinkedHashSet<ZSetOperations.TypedTuple<String>>();
        entries.add(new DefaultTypedTuple<>("2", 10.0));
        entries.add(new DefaultTypedTuple<>("1", 5.0));
        when(ranks.reverseRangeWithScores(anyString(), eq(0L), eq(9L))).thenReturn(entries);
        assertEquals(List.of(new Rank(2L, 10), new Rank(1L, 5)), service.top());
    }

    @Test
    void handlesEmptyRankingAndDeletesStats() {
        assertTrue(service.top().isEmpty());
        service.delete(1L);
        verify(redis).delete("views:1");
        verify(ranks).remove(startsWith("top:"), eq("1"));
    }
}
