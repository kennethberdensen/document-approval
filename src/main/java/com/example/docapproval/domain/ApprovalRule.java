package com.example.docapproval.domain;

import java.math.BigDecimal;

public record ApprovalRule(int stepOrder, Role role, BigDecimal minAmount) {
}
