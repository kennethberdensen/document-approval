package com.example.docapproval.domain;

import java.time.LocalDateTime;

public record AuditEvent(Long id, Long requestId, String requestNo, Long actorId, String actorName, String action,
                         Status fromStatus, Status toStatus, String detail, LocalDateTime occurredAt) {
}
