package com.example.docapproval.web;

import com.example.docapproval.config.AppPrincipal;
import com.example.docapproval.domain.PrintMethod;
import com.example.docapproval.domain.PurchaseRequest;
import com.example.docapproval.domain.Status;
import com.example.docapproval.domain.Step;
import com.example.docapproval.domain.User;
import com.example.docapproval.domain.WorkflowPolicy;
import com.example.docapproval.repo.RequestMapper;
import com.example.docapproval.service.PrintService;
import com.example.docapproval.service.QzSigner;
import com.example.docapproval.service.RequestForm;
import com.example.docapproval.service.RequestService;
import com.example.docapproval.service.WorkflowException;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Base64;
import java.util.List;
import java.util.Map;

@Controller
public class RequestController {

    private final RequestService service;
    private final PrintService printing;
    private final RequestMapper requests;
    private final QzSigner signer;

    public RequestController(RequestService service, PrintService printing, RequestMapper requests, QzSigner signer) {
        this.service = service;
        this.printing = printing;
        this.requests = requests;
        this.signer = signer;
    }

    @ModelAttribute("me")
    public User me(@AuthenticationPrincipal AppPrincipal principal) {
        return principal == null ? null : principal.user();
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/")
    public String dashboard(@ModelAttribute("me") User me, @RequestParam(required = false) Status status, Model model) {
        List<PurchaseRequest> visible = service.visibleTo(me);
        model.addAttribute("awaiting", service.awaiting(me));
        model.addAttribute("requests", status == null ? visible
                : visible.stream().filter(r -> r.getStatus() == status).toList());
        model.addAttribute("statuses", Status.values());
        model.addAttribute("status", status);
        model.addAttribute("canCreate", WorkflowPolicy.canCreate(me));
        return "dashboard";
    }

    @GetMapping("/audit")
    public String audit(Model model) {
        model.addAttribute("events", requests.recentAudit(500));
        return "audit";
    }

    @GetMapping("/requests/new")
    public String newForm(@ModelAttribute("me") User me, Model model) {
        if (!WorkflowPolicy.canCreate(me)) {
            throw WorkflowException.forbidden("Your role cannot raise purchase requests.");
        }
        RequestForm form = new RequestForm();
        form.getItems().add(new RequestForm.Line());
        return form(model, form, null);
    }

    @PostMapping("/requests")
    public String create(@ModelAttribute("me") User me, @ModelAttribute("form") RequestForm form,
                         BindingResult binding, Model model, RedirectAttributes flash) {
        try {
            checkNumbers(binding);
            long id = service.create(me, form);
            flash.addFlashAttribute("message", "Draft saved.");
            return "redirect:/requests/" + id;
        } catch (WorkflowException e) {
            model.addAttribute("error", e.getMessage());
            return form(model, form, null);
        }
    }

    @GetMapping("/requests/{id}/edit")
    public String editForm(@ModelAttribute("me") User me, @PathVariable long id, Model model) {
        PurchaseRequest request = service.get(me, id);
        if (!WorkflowPolicy.canEdit(me, request)) {
            throw WorkflowException.forbidden("This request can no longer be edited.");
        }
        RequestForm form = new RequestForm();
        form.setTitle(request.getTitle());
        form.setJustification(request.getJustification());
        form.setVersion(request.getVersion());
        requests.items(id).forEach(i -> form.getItems().add(
                new RequestForm.Line(i.description(), i.quantity(), i.unit(), i.unitPrice())));
        return form(model, form, request);
    }

    @PostMapping("/requests/{id}")
    public String edit(@ModelAttribute("me") User me, @PathVariable long id, @ModelAttribute("form") RequestForm form,
                       BindingResult binding, Model model, RedirectAttributes flash) {
        try {
            checkNumbers(binding);
            service.edit(me, id, form);
            flash.addFlashAttribute("message", "Changes saved.");
            return "redirect:/requests/" + id;
        } catch (WorkflowException e) {
            if (e.getStatus() != 400) {
                throw e;
            }
            model.addAttribute("error", e.getMessage());
            return form(model, form, service.get(me, id));
        }
    }

    private static void checkNumbers(BindingResult binding) {
        if (binding.hasErrors()) {
            throw WorkflowException.invalid("Quantities and prices must be plain numbers.");
        }
    }

    private static String form(Model model, RequestForm form, PurchaseRequest request) {
        model.addAttribute("form", form);
        model.addAttribute("request", request);
        return "requests/form";
    }

    @GetMapping("/requests/{id}")
    public String detail(@ModelAttribute("me") User me, @PathVariable long id, Model model) {
        PurchaseRequest request = service.get(me, id);
        Step current = service.currentStep(request);
        model.addAttribute("request", request);
        model.addAttribute("items", requests.items(id));
        model.addAttribute("steps", requests.steps(id));
        model.addAttribute("jobs", requests.printJobs(id));
        model.addAttribute("events", requests.audit(id));
        model.addAttribute("canEdit", WorkflowPolicy.canEdit(me, request));
        model.addAttribute("canDecide", WorkflowPolicy.canDecide(me, request, current));
        model.addAttribute("canPrint", WorkflowPolicy.canPrint(me, request));
        model.addAttribute("current", current);
        model.addAttribute("qzSigned", signer.isConfigured());
        return "requests/detail";
    }

    @PostMapping("/requests/{id}/submit")
    public String submit(@ModelAttribute("me") User me, @PathVariable long id, @RequestParam int version,
                         RedirectAttributes flash) {
        service.submit(me, id, version);
        flash.addFlashAttribute("message", "Submitted for approval.");
        return "redirect:/requests/" + id;
    }

    @PostMapping("/requests/{id}/approve")
    public String approve(@ModelAttribute("me") User me, @PathVariable long id, @RequestParam int version,
                          @RequestParam(required = false) String remarks, RedirectAttributes flash) {
        service.approve(me, id, version, remarks);
        flash.addFlashAttribute("message", "Approval recorded.");
        return "redirect:/requests/" + id;
    }

    @PostMapping("/requests/{id}/return")
    public String sendBack(@ModelAttribute("me") User me, @PathVariable long id, @RequestParam int version,
                           @RequestParam(required = false) String remarks, RedirectAttributes flash) {
        service.sendBack(me, id, version, remarks);
        flash.addFlashAttribute("message", "Rejected and returned to the requester.");
        return "redirect:/requests/" + id;
    }

    @GetMapping("/requests/{id}/preview.pdf")
    public ResponseEntity<byte[]> preview(@ModelAttribute("me") User me, @PathVariable long id) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename("preview-" + id + ".pdf").build().toString())
                .body(printing.preview(me, id));
    }

    /** Issues one numbered copy. A POST, because it changes the print count. */
    @PostMapping(value = "/requests/{id}/print", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public Map<String, Object> print(@ModelAttribute("me") User me, @PathVariable long id,
                                     @RequestParam PrintMethod method,
                                     @RequestParam(required = false) String printerName,
                                     @RequestParam(required = false) String reason) {
        PrintService.IssuedCopy copy = printing.issue(me, id, method, printerName, reason);
        return Map.of("copyNo", copy.copyNo(), "copyLabel", copy.copyLabel(), "fileName", copy.fileName(),
                "pdf", Base64.getEncoder().encodeToString(copy.pdf()));
    }
}
