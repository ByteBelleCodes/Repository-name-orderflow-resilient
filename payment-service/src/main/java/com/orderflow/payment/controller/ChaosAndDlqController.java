package com.orderflow.payment.controller;

import com.orderflow.payment.domain.Payment;
import com.orderflow.payment.dto.*;
import com.orderflow.payment.service.DlqService;
import com.orderflow.payment.service.FaultInjectionService;
import com.orderflow.payment.service.PaymentProcessorService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class ChaosAndDlqController {

    private final FaultInjectionService faultInjectionService;
    private final DlqService dlqService;
    private final PaymentProcessorService paymentProcessorService;

    public ChaosAndDlqController(FaultInjectionService faultInjectionService,
                                 DlqService dlqService,
                                 PaymentProcessorService paymentProcessorService) {
        this.faultInjectionService = faultInjectionService;
        this.dlqService = dlqService;
        this.paymentProcessorService = paymentProcessorService;
    }

    @GetMapping("/chaos/fault-mode")
    public ResponseEntity<FaultModeResponse> getFaultMode() {
        return ResponseEntity.ok(faultInjectionService.getStatus());
    }

    @PutMapping("/chaos/fault-mode")
    public ResponseEntity<FaultModeResponse> updateFaultMode(@Valid @RequestBody FaultModeRequest request) {
        return ResponseEntity.ok(faultInjectionService.setMode(request.mode(), request.delayMs()));
    }

    @GetMapping("/dlq")
    public ResponseEntity<List<DlqRecordResponse>> listDlq() {
        return ResponseEntity.ok(dlqService.listDlqRecords());
    }

    @PostMapping("/dlq/{id}/replay")
    public ResponseEntity<ReplayResponse> replayOne(@PathVariable UUID id) {
        return ResponseEntity.ok(dlqService.replayById(id));
    }

    @PostMapping("/dlq/replay-all")
    public ResponseEntity<ReplayResponse> replayAll() {
        return ResponseEntity.ok(dlqService.replayAllOpen());
    }

    @GetMapping("/payments")
    public ResponseEntity<List<Payment>> listPayments() {
        return ResponseEntity.ok(paymentProcessorService.getRecentPayments());
    }

    @GetMapping("/payments/metrics")
    public ResponseEntity<PaymentMetricsResponse> paymentMetrics() {
        return ResponseEntity.ok(paymentProcessorService.getMetrics());
    }
}
