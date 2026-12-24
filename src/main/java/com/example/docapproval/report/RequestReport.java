package com.example.docapproval.report;

import com.example.docapproval.domain.Item;
import com.example.docapproval.domain.PurchaseRequest;
import com.example.docapproval.domain.Step;
import com.example.docapproval.domain.StepStatus;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.data.JRBeanCollectionDataSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class RequestReport {

    /** What distinguishes one printout of a request from another. */
    public record Copy(String label, String watermark, String issuedTo, LocalDateTime issuedAt) {}

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm", Locale.ENGLISH);

    private final JasperReport template;

    public RequestReport() {
        try (InputStream in = new ClassPathResource("reports/purchase-request.jrxml").getInputStream()) {
            template = JasperCompileManager.compileReport(in);
        } catch (IOException | JRException e) {
            throw new IllegalStateException("Cannot compile the report template", e);
        }
    }

    public byte[] render(PurchaseRequest request, List<Item> items, List<Step> steps, Copy copy) {
        try {
            return JasperExportManager.exportReportToPdf(fill(request, items, steps, copy));
        } catch (JRException e) {
            throw new IllegalStateException("Cannot render " + request.getRequestNo(), e);
        }
    }

    public JasperPrint fill(PurchaseRequest request, List<Item> items, List<Step> steps, Copy copy)
            throws JRException {
        Map<String, Object> p = new HashMap<>();
        p.put("requestNo", request.getRequestNo());
        p.put("title", request.getTitle());
        p.put("justification", request.getJustification());
        p.put("requester", request.getRequesterName());
        p.put("department", request.getDepartmentName());
        p.put("status", request.getStatus().name());
        p.put("created", request.getCreatedAt().format(TIME));
        p.put("total", request.getTotalAmount());
        p.put("approvals", approvals(request, steps));
        p.put("copyLabel", copy.label());
        p.put("issued", "Issued to " + copy.issuedTo() + " on " + copy.issuedAt().format(TIME));
        p.put("watermark", copy.watermark() == null ? null : new Watermark(copy.watermark()));
        p.put("REPORT_LOCALE", Locale.US);
        return JasperFillManager.fillReport(template, p, new JRBeanCollectionDataSource(items));
    }

    private static String approvals(PurchaseRequest request, List<Step> steps) {
        String text = steps.stream()
                .filter(s -> s.roundNo() == request.getRoundNo())
                .map(s -> s.status() == StepStatus.PENDING || s.status() == StepStatus.CANCELLED
                        ? s.stepOrder() + ". " + s.role().getLabel() + ": " + s.status().name().toLowerCase()
                        : s.stepOrder() + ". " + s.role().getLabel() + ": " + s.status().name().toLowerCase()
                                + " by " + s.decidedByName() + " on " + s.decidedAt().format(TIME)
                                + (s.remarks() == null ? "" : "\n     \"" + s.remarks() + "\""))
                .collect(Collectors.joining("\n"));
        return text.isEmpty() ? "Not yet submitted." : text;
    }
}
