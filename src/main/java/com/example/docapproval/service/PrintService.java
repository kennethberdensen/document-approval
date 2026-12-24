package com.example.docapproval.service;

import com.example.docapproval.domain.CopyLabel;
import com.example.docapproval.domain.PrintMethod;
import com.example.docapproval.domain.PurchaseRequest;
import com.example.docapproval.domain.Status;
import com.example.docapproval.domain.User;
import com.example.docapproval.domain.WorkflowPolicy;
import com.example.docapproval.report.RequestReport;
import com.example.docapproval.repo.RequestMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class PrintService {

    public record IssuedCopy(int copyNo, String copyLabel, String fileName, byte[] pdf) {}

    private final RequestMapper requests;
    private final RequestService requestService;
    private final RequestReport report;
    private final Clock clock;

    public PrintService(RequestMapper requests, RequestService requestService, RequestReport report, Clock clock) {
        this.requests = requests;
        this.requestService = requestService;
        this.report = report;
        this.clock = clock;
    }

    /** An unofficial, watermarked PDF. Not counted and not recorded. */
    @Transactional(readOnly = true)
    public byte[] preview(User user, long id) {
        PurchaseRequest request = requestService.get(user, id);
        return report.render(request, requests.items(id), requests.steps(id),
                new RequestReport.Copy("PREVIEW - NOT AN OFFICIAL COPY",
                        CopyLabel.previewWatermark(request.getStatus()), user.fullName(), now()));
    }

    /**
     * Issues the next numbered copy. The row lock makes copy numbers unique and gap free, and a
     * rendering failure rolls everything back, so a number is only used up when a PDF was produced.
     */
    public IssuedCopy issue(User user, long id, PrintMethod method, String printerName, String reason) {
        requests.lock(id);
        PurchaseRequest request = requestService.get(user, id);
        if (!WorkflowPolicy.canPrint(user, request)) {
            throw WorkflowException.forbidden("Only the requester, Finance or an auditor can print, "
                    + "and only once the request is approved.");
        }
        int copyNo = request.getPrintCount() + 1;
        String why = RequestService.clean(reason, 300);
        if (copyNo > 1 && why == null) {
            throw WorkflowException.invalid("A reason is required to reprint.");
        }
        String printer = method == PrintMethod.QZ ? RequestService.clean(printerName, 200) : null;
        LocalDateTime now = now();

        Status from = request.getStatus();
        request.setPrintCount(copyNo);
        request.setStatus(Status.PRINTED);
        request.setUpdatedAt(now);
        requests.update(request);
        requests.insertPrintJob(id, copyNo, user.id(), now, method, printer, why);

        String label = CopyLabel.official(copyNo);
        String detail = label + " via " + (method == PrintMethod.QZ ? "QZ Tray" : "PDF download")
                + (printer == null ? "" : " to " + printer) + (why == null ? "" : ": " + why);
        requests.insertAudit(id, user.id(), copyNo == 1 ? "PRINTED" : "REPRINTED", from, Status.PRINTED,
                detail, now);

        byte[] pdf = report.render(request, requests.items(id), requests.steps(id),
                new RequestReport.Copy(label, CopyLabel.officialWatermark(copyNo), user.fullName(), now));
        String fileName = request.getRequestNo() + "-" + (copyNo == 1 ? "original" : "reprint-" + (copyNo - 1))
                + ".pdf";
        return new IssuedCopy(copyNo, label, fileName, pdf);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MILLIS);
    }
}
