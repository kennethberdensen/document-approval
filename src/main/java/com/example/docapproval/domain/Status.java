package com.example.docapproval.domain;

public enum Status {
    DRAFT, SUBMITTED, RETURNED, APPROVED, PRINTED;

    public boolean isEditable() { return this == DRAFT || this == RETURNED; }

    public boolean isPrintable() { return this == APPROVED || this == PRINTED; }
}
