package com.example.docapproval.domain;

public enum Role {
    EMPLOYEE("Employee"), MANAGER("Department manager"), FINANCE("Finance"), DIRECTOR("Director"), ADMIN("Auditor");

    private final String label;

    Role(String label) { this.label = label; }

    public String getLabel() { return label; }
}
