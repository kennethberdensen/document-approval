package com.example.docapproval.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** What a requester types into the form. */
public class RequestForm {
    private String title = "";
    private String justification = "";
    private int version;
    private List<Line> items = new ArrayList<>();

    public static class Line {
        private String description;
        private BigDecimal quantity;
        private String unit;
        private BigDecimal unitPrice;

        public Line() {}

        public Line(String description, BigDecimal quantity, String unit, BigDecimal unitPrice) {
            this.description = description;
            this.quantity = quantity;
            this.unit = unit;
            this.unitPrice = unitPrice;
        }

        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public BigDecimal getQuantity() { return quantity; }
        public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
        public String getUnit() { return unit; }
        public void setUnit(String unit) { this.unit = unit; }
        public BigDecimal getUnitPrice() { return unitPrice; }
        public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice; }
    }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getJustification() { return justification; }
    public void setJustification(String justification) { this.justification = justification; }
    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }
    public List<Line> getItems() { return items; }
    public void setItems(List<Line> items) { this.items = items; }
}
