package com.example.docapproval.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record Item(int lineNo, String description, BigDecimal quantity, String unit, BigDecimal unitPrice) {

    public BigDecimal getAmount() {
        return quantity.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);
    }

    // JavaBean getters so that JasperReports and templates can read the record.
    public int getLineNo() { return lineNo; }
    public String getDescription() { return description; }
    public BigDecimal getQuantity() { return quantity; }
    public String getUnit() { return unit; }
    public BigDecimal getUnitPrice() { return unitPrice; }
}
