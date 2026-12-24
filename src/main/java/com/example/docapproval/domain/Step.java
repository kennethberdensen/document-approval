package com.example.docapproval.domain;

import java.time.LocalDateTime;

public record Step(Long id, Long requestId, int roundNo, int stepOrder, Role role, StepStatus status,
                   Long decidedBy, String decidedByName, LocalDateTime decidedAt, String remarks) {
}
