package com.orderflow.order.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class RateLimiterService {

    private static final Logger log = LoggerFactory.getLogger(RateLimiterService.class);
    private static final String KEY_PREFIX = "orderflow:ratelimit:";

    private final StringRedisTemplate redisTemplate;
    private final int maxRequests;
    private final int windowSeconds;
    private final AtomicLong rateLimitedCount = new AtomicLong(0);

    public RateLimiterService(StringRedisTemplate redisTemplate,
                              @Value("${orderflow.rate-limit.max-requests:10}") int maxRequests,
                              @Value("${orderflow.rate-limit.window-seconds:10}") int windowSeconds) {
        this.redisTemplate = redisTemplate;
        this.maxRequests = maxRequests;
        this.windowSeconds = windowSeconds;
    }

    /**
     * Sliding-window rate limiter using a Redis sorted set (ZSET).
     * Fails open if Redis is temporarily unavailable so orders are not hard-blocked by cache blips.
     */
    public RateLimitResult checkLimit(String clientKey) {
        long nowMillis = Instant.now().toEpochMilli();
        long windowStartMillis = nowMillis - (windowSeconds * 1000L);
        long resetEpochSeconds = (nowMillis / 1000L) + windowSeconds;
        String key = KEY_PREFIX + clientKey;

        try {
            var zSet = redisTemplate.opsForZSet();
            zSet.removeRangeByScore(key, 0, windowStartMillis);
            Long currentCount = zSet.zCard(key);
            long count = currentCount == null ? 0L : currentCount;

            if (count >= maxRequests) {
                rateLimitedCount.incrementAndGet();
                log.warn("Rate limit exceeded for clientKey={} count={}/{} window={}s",
                        clientKey, count, maxRequests, windowSeconds);
                return new RateLimitResult(false, maxRequests, 0, resetEpochSeconds, windowSeconds);
            }

            zSet.add(key, UUID.randomUUID().toString(), nowMillis);
            redisTemplate.expire(key, Duration.ofSeconds(windowSeconds + 1));

            long remaining = Math.max(0, maxRequests - (count + 1));
            return new RateLimitResult(true, maxRequests, remaining, resetEpochSeconds, 0);
        } catch (Exception ex) {
            log.warn("Redis rate limiter unavailable; failing open for clientKey={}: {}", clientKey, ex.getMessage());
            return new RateLimitResult(true, maxRequests, maxRequests, resetEpochSeconds, 0);
        }
    }

    public long getRateLimitedCount() {
        return rateLimitedCount.get();
    }

    public record RateLimitResult(
            boolean allowed,
            int limit,
            long remaining,
            long resetEpochSeconds,
            long retryAfterSeconds
    ) {
    }
}
