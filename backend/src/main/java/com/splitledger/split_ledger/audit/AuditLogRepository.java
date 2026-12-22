package com.splitledger.split_ledger.audit;

import org.springframework.data.repository.Repository;

public interface AuditLogRepository extends Repository<AuditLog, Long> {
    AuditLog save(AuditLog log);
}