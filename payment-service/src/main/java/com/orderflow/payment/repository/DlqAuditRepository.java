package com.orderflow.payment.repository;

import com.orderflow.payment.domain.DlqAuditRecord;
import com.orderflow.payment.domain.DlqStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DlqAuditRepository extends JpaRepository<DlqAuditRecord, UUID> {
    List<DlqAuditRecord> findAllByOrderByFailedAtDesc();
    List<DlqAuditRecord> findByStatusOrderByFailedAtAsc(DlqStatus status);
    long countByStatus(DlqStatus status);
}
