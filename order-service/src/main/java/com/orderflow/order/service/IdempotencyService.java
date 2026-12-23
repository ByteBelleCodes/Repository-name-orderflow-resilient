package com.orderflow.order.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.orderflow.order.domain.IdempotencyKeyRecord;
import com.orderflow.order.dto.OrderResponse;
import com.orderflow.order.repository.IdempotencyKeyRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class IdempotencyService {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyService.class);
    private static final String REDIS_PREFIX = "orderflow:idempotency:";

    private final StringRedisTemplate redisTemplate;
    private final IdempotencyKeyRepository repository;
    private final ObjectMapper objectMapper;
    private final Duration ttl;
    private final AtomicLong duplicatesBlocked = new AtomicLong(0);

    public IdempotencyService(StringRedisTemplate redisTemplate,
                              IdempotencyKeyRepository repository,
                              ObjectMapper objectMapper,
                              @Value("${orderflow.idempotency.ttl-hours:24}") long ttlHours) {
        this.redisTemplate = redisTemplate;
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.ttl = Duration.ofHours(ttlHours);
    }

    public Optional<OrderResponse> findExistingResponse(String idempotencyKey) {
        String redisKey = REDIS_PREFIX + idempotencyKey;

        // 1. Fast path: Redis cache lookup
        try {
            String cached = redisTemplate.opsForValue().get(redisKey);
            if (cached != null) {
                duplicatesBlocked.incrementAndGet();
                log.info("Idempotency HIT (Redis) for key={}", idempotencyKey);
                OrderResponse parsed = objectMapper.readValue(cached, OrderResponse.class);
                return Optional.of(parsed.asReplay());
            }
        } catch (Exception ex) {
            log.warn("Redis lookup failed for idempotencyKey={}, falling back to Postgres: {}",
                    idempotencyKey, ex.getMessage());
        }

        // 2. Durable fallback: PostgreSQL lookup
        return repository.findById(idempotencyKey)
                .filter(record -> record.getExpiresAt().isAfter(Instant.now()))
                .map(record -> {
                    try {
                        duplicatesBlocked.incrementAndGet();
                        log.info("Idempotency HIT (Postgres) for key={}", idempotencyKey);
                        cacheInRedis(idempotencyKey, record.getResponseBody());
                        OrderResponse parsed = objectMapper.readValue(record.getResponseBody(), OrderResponse.class);
                        return parsed.asReplay();
                    } catch (Exception ex) {
                        throw new IllegalStateException("Failed to deserialize cached idempotency response", ex);
                    }
                });
    }

    public void persistKey(String idempotencyKey, UUID orderId, OrderResponse response, int httpStatus) {
        try {
            String json = objectMapper.writeValueAsString(response);
            Instant expiresAt = Instant.now().plus(ttl);
            repository.save(new IdempotencyKeyRecord(idempotencyKey, orderId, json, httpStatus, expiresAt));
            cacheInRedis(idempotencyKey, json);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to persist idempotency key: " + idempotencyKey, ex);
        }
    }

    public void cacheInRedis(String idempotencyKey, String jsonPayload) {
        try {
            redisTemplate.opsForValue().set(REDIS_PREFIX + idempotencyKey, jsonPayload, ttl);
        } catch (Exception ex) {
            log.warn("Unable to populate Redis idempotency cache for key={}: {}", idempotencyKey, ex.getMessage());
        }
    }

    public long getDuplicatesBlocked() {
        return duplicatesBlocked.get();
    }
}
