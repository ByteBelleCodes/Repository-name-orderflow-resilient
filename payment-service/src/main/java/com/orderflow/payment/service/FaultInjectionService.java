package com.orderflow.payment.service;

import com.orderflow.payment.domain.FaultMode;
import com.orderflow.payment.dto.FaultModeResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class FaultInjectionService {

    private static final Logger log = LoggerFactory.getLogger(FaultInjectionService.class);

    private final AtomicReference<FaultMode> currentMode = new AtomicReference<>(FaultMode.NORMAL);
    private final AtomicInteger delayMs = new AtomicInteger(1500);
    private final AtomicReference<Instant> updatedAt = new AtomicReference<>(Instant.now());

    public FaultMode getMode() {
        return currentMode.get();
    }

    public int getDelayMs() {
        return delayMs.get();
    }

    public FaultModeResponse getStatus() {
        FaultMode mode = currentMode.get();
        return new FaultModeResponse(mode, delayMs.get(), mode.getDescription(), updatedAt.get());
    }

    public FaultModeResponse setMode(FaultMode mode, Integer newDelayMs) {
        currentMode.set(mode);
        if (newDelayMs != null && newDelayMs >= 0) {
            delayMs.set(newDelayMs);
        }
        updatedAt.set(Instant.now());
        log.warn("Chaos fault mode updated to mode={} delayMs={}", mode, delayMs.get());
        return getStatus();
    }
}
