package com.orderflow.order.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.orderflow.order.domain.IdempotencyKeyRecord;
import com.orderflow.order.domain.OrderStatus;
import com.orderflow.order.dto.OrderResponse;
import com.orderflow.order.repository.IdempotencyKeyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class IdempotencyServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private IdempotencyKeyRepository repository;

    private ObjectMapper objectMapper;
    private IdempotencyService idempotencyService;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        idempotencyService = new IdempotencyService(redisTemplate, repository, objectMapper, 24);
    }

    @Test
    void returnsCachedReplayFromRedisHit() throws Exception {
        OrderResponse original = new OrderResponse(
                UUID.randomUUID(), "cust-1", "SKU-1", 1, new BigDecimal("25.00"),
                "USD", OrderStatus.PENDING, null, "corr-1", "key-redis",
                Instant.now(), Instant.now(), false
        );
        when(valueOperations.get("orderflow:idempotency:key-redis"))
                .thenReturn(objectMapper.writeValueAsString(original));

        Optional<OrderResponse> result = idempotencyService.findExistingResponse("key-redis");

        assertThat(result).isPresent();
        assertThat(result.get().idempotentReplay()).isTrue();
        assertThat(idempotencyService.getDuplicatesBlocked()).isEqualTo(1);
        verifyNoInteractions(repository);
    }

    @Test
    void fallsBackToPostgresWhenRedisMisses() throws Exception {
        UUID orderId = UUID.randomUUID();
        OrderResponse original = new OrderResponse(
                orderId, "cust-1", "SKU-1", 1, new BigDecimal("25.00"),
                "USD", OrderStatus.PENDING, null, "corr-1", "key-pg",
                Instant.now(), Instant.now(), false
        );
        String json = objectMapper.writeValueAsString(original);
        when(valueOperations.get("orderflow:idempotency:key-pg")).thenReturn(null);
        when(repository.findById("key-pg")).thenReturn(Optional.of(
                new IdempotencyKeyRecord("key-pg", orderId, json, 201, Instant.now().plusSeconds(3600))
        ));

        Optional<OrderResponse> result = idempotencyService.findExistingResponse("key-pg");

        assertThat(result).isPresent();
        assertThat(result.get().id()).isEqualTo(orderId);
        assertThat(result.get().idempotentReplay()).isTrue();
        assertThat(idempotencyService.getDuplicatesBlocked()).isEqualTo(1);
    }
}
