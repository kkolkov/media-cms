package com.cms.media.service;

import com.cms.media.dto.Rank;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
public class StatsService {
    private final StringRedisTemplate redis;

    public StatsService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public long view(Long id) {
        Long count = redis.opsForValue().increment("views:" + id);
        String key = hourKey();
        redis.opsForZSet().incrementScore(key, id.toString(), 1);
        redis.expire(key, Duration.ofHours(2));
        return count == null ? 0 : count;
    }

    public long views(Long id) {
        String value = redis.opsForValue().get("views:" + id);
        return value == null ? 0 : Long.parseLong(value);
    }

    public List<Rank> top() {
        var values = redis.opsForZSet().reverseRangeWithScores(hourKey(), 0, 9);
        if (values == null) {
            return List.of();
        }
        return values.stream().map(value -> new Rank(Long.parseLong(value.getValue()),
                value.getScore().longValue())).toList();
    }

    public void delete(Long id) {
        redis.delete("views:" + id);
        redis.opsForZSet().remove(hourKey(), id.toString());
    }

    private String hourKey() {
        return "top:" + Instant.now().getEpochSecond() / 3600;
    }
}
