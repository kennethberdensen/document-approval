package com.example.docapproval.domain;

import java.time.LocalDateTime;

public record PrintJob(Long id, Long requestId, int copyNo, Long printedBy, String printedByName,
                       LocalDateTime printedAt, PrintMethod method, String printerName, String reason) {

    public String getCopyLabel() { return CopyLabel.official(copyNo); }
}
