package com.cms.media.service;

import com.cms.media.dto.Rank;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.dao.DataAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
public class StatsService {
    private static final Logger log = LoggerFactory.getLogger(StatsService.class);
    private final StringRedisTemplate redis;

    public StatsService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public long view(Long id) {
        return available(() -> {
            Long count = redis.opsForValue().increment("views:" + id);
            String key = hourKey();
            redis.opsForZSet().incrementScore(key, id.toString(), 1);
            redis.expire(key, Duration.ofHours(2));
            return count == null ? 0 : count;
        });
    }

    public long views(Long id) {
        return available(() -> {
            String value = redis.opsForValue().get("views:" + id);
            return value == null ? 0 : Long.parseLong(value);
        });
    }

    public List<Rank> top() {
        return available(() -> {
            var values = redis.opsForZSet().reverseRangeWithScores(hourKey(), 0, 9);
            if (values == null) {
                return List.of();
            }
            return values.stream().map(value -> new Rank(Long.parseLong(value.getValue()),
                    value.getScore().longValue())).toList();
        });
    }

    public void delete(Long id) {
        try {
            redis.delete("views:" + id);
            redis.opsForZSet().remove(hourKey(), id.toString());
        } catch (DataAccessException e) {
            log.warn("Could not clean up Redis statistics for content {}", id, e);
        }
    }

    private <T> T available(Supplier<T> operation) {
        try {
            return operation.get();
        } catch (DataAccessException e) {
            log.warn("Redis statistics are unavailable", e);
            throw new StatisticsUnavailableException(e);
        }
    }

    private String hourKey() {
        return "top:" + Instant.now().getEpochSecond() / 3600;
    }
}
