package com.example.docapproval.service;

import com.example.docapproval.domain.ApprovalRule;
import com.example.docapproval.domain.Item;
import com.example.docapproval.domain.PurchaseRequest;
import com.example.docapproval.domain.Role;
import com.example.docapproval.domain.Status;
import com.example.docapproval.domain.Step;
import com.example.docapproval.domain.StepStatus;
import com.example.docapproval.domain.User;
import com.example.docapproval.domain.WorkflowPolicy;
import com.example.docapproval.repo.RequestMapper;
import com.example.docapproval.repo.UserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Every state change. Each one locks the request row, re-reads the current state, checks the
 * rules, writes, and records an audit event in the same transaction.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class RequestService {

    public static final int MAX_LINES = 200;
    private static final BigDecimal MAX_TOTAL = new BigDecimal("999999999999.99");

    private final RequestMapper requests;
    private final UserMapper users;
    private final Clock clock;

    public RequestService(RequestMapper requests, UserMapper users, Clock clock) {
        this.requests = requests;
        this.users = users;
        this.clock = clock;
    }

    // ---- reading -----------------------------------------------------------------------------

    public PurchaseRequest get(User user, long id) {
        PurchaseRequest request = requests.find(id);
        if (request == null || !WorkflowPolicy.canView(user, request)) {
            throw WorkflowException.notFound(); // do not reveal that a hidden request exists
        }
        return request;
    }

    public List<PurchaseRequest> visibleTo(User user) {
        return requests.findAll().stream().filter(r -> WorkflowPolicy.canView(user, r)).toList();
    }

    public List<PurchaseRequest> awaiting(User user) {
        return visibleTo(user).stream()
                .filter(r -> r.getStatus() == Status.SUBMITTED)
                .filter(r -> WorkflowPolicy.canDecide(user, r, currentStep(r)))
                .toList();
    }

    /** The first undecided step of the current submission, or null. */
    public Step currentStep(PurchaseRequest request) {
        return requests.steps(request.getId()).stream()
                .filter(s -> s.roundNo() == request.getRoundNo() && s.status() == StepStatus.PENDING)
                .findFirst().orElse(null);
    }

    // ---- writing -----------------------------------------------------------------------------

    public long create(User user, RequestForm form) {
        if (!WorkflowPolicy.canCreate(user)) {
            throw WorkflowException.forbidden("Your role cannot raise purchase requests.");
        }
        List<Item> items = validate(form);
        LocalDateTime now = now();
        PurchaseRequest request = new PurchaseRequest();
        request.setRequesterId(user.id());
        request.setDepartmentId(user.departmentId());
        request.setStatus(Status.DRAFT);
        request.setTitle(form.getTitle().strip());
        request.setJustification(form.getJustification().strip());
        request.setTotalAmount(total(items));
        request.setCreatedAt(now);
        request.setUpdatedAt(now);
        requests.insert(request);
        items.forEach(item -> requests.insertItem(request.getId(), item));

        request.setRequestNo("PR-%d-%05d".formatted(now.getYear(), request.getId()));
        requests.update(request);
        audit(request, user, "CREATED", null, "Draft created");
        return request.getId();
    }

    public void edit(User user, long id, RequestForm form) {
        PurchaseRequest request = lockFor(user, id, form.getVersion());
        if (!WorkflowPolicy.canEdit(user, request)) {
            throw WorkflowException.forbidden("Only the requester can edit a draft or returned request.");
        }
        List<Item> items = validate(form);
        request.setTitle(form.getTitle().strip());
        request.setJustification(form.getJustification().strip());
        request.setTotalAmount(total(items));
        request.setUpdatedAt(now());
        requests.deleteItems(id);
        items.forEach(item -> requests.insertItem(id, item));
        requests.update(request);
        audit(request, user, "EDITED", request.getStatus(), "Total " + request.getTotalAmount().toPlainString());
    }

    public void submit(User user, long id, int version) {
        PurchaseRequest request = lockFor(user, id, version);
        if (!WorkflowPolicy.canEdit(user, request)) {
            throw WorkflowException.forbidden("Only the requester can submit a draft or returned request.");
        }
        List<ApprovalRule> chain = users.approvalRules().stream()
                .filter(rule -> request.getTotalAmount().compareTo(rule.minAmount()) >= 0)
                .toList();
        if (chain.isEmpty()) {
            throw WorkflowException.invalid("No approval rule applies to this request.");
        }
        for (ApprovalRule rule : chain) {
            Long department = rule.role() == Role.MANAGER ? request.getDepartmentId() : null;
            if (users.countApprovers(rule.role(), department, request.getRequesterId()) == 0) {
                throw WorkflowException.invalid(
                        "Nobody other than you can approve the '" + rule.role().getLabel() + "' step.");
            }
        }
        Status from = request.getStatus();
        request.setRoundNo(request.getRoundNo() + 1);
        request.setStatus(Status.SUBMITTED);
        request.setUpdatedAt(now());
        chain.forEach(rule -> requests.insertStep(id, request.getRoundNo(), rule.stepOrder(), rule.role()));
        requests.update(request);
        audit(request, user, "SUBMITTED", from, chain.size() + " approval step(s)");
    }

    public void approve(User user, long id, int version, String remarks) {
        PurchaseRequest request = lockFor(user, id, version);
        Step step = decidableStep(user, request);
        decide(step, StepStatus.APPROVED, user, clean(remarks, 500));

        boolean finished = currentStep(request) == null;
        Status from = request.getStatus();
        if (finished) {
            request.setStatus(Status.APPROVED);
        }
        request.setUpdatedAt(now());
        requests.update(request);
        audit(request, user, "APPROVED", from, step.role().getLabel() + " step" + suffix(remarks));
    }

    /** Rejects the request and returns it to the requester, who may correct and resubmit it. */
    public void sendBack(User user, long id, int version, String remarks) {
        PurchaseRequest request = lockFor(user, id, version);
        Step step = decidableStep(user, request);
        String reason = clean(remarks, 500);
        if (reason == null) {
            throw WorkflowException.invalid("Say why you are returning the request.");
        }
        decide(step, StepStatus.RETURNED, user, reason);
        requests.cancelPendingSteps(id);

        Status from = request.getStatus();
        request.setStatus(Status.RETURNED);
        request.setUpdatedAt(now());
        requests.update(request);
        audit(request, user, "RETURNED", from, step.role().getLabel() + " step" + suffix(reason));
    }

    // ---- helpers -----------------------------------------------------------------------------

    /** Locks the row and refuses the change if it moved on since the caller looked at it. */
    private PurchaseRequest lockFor(User user, long id, int version) {
        requests.lock(id);
        PurchaseRequest request = get(user, id);
        if (request.getVersion() != version) {
            throw WorkflowException.conflict(
                    "Someone else changed this request while you were looking at it. Review it and try again.");
        }
        return request;
    }

    private Step decidableStep(User user, PurchaseRequest request) {
        Step step = currentStep(request);
        if (!WorkflowPolicy.canDecide(user, request, step)) {
            throw WorkflowException.forbidden("This request is not waiting for your decision.");
        }
        return step;
    }

    private void decide(Step step, StepStatus status, User user, String remarks) {
        if (requests.decideStep(step.id(), status, user.id(), now(), remarks) != 1) {
            throw WorkflowException.conflict("That step has already been decided.");
        }
    }

    private void audit(PurchaseRequest request, User user, String action, Status from, String detail) {
        requests.insertAudit(request.getId(), user.id(), action, from, request.getStatus(), detail, now());
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MILLIS);
    }

    private static String suffix(String remarks) {
        String text = clean(remarks, 500);
        return text == null ? "" : ": " + text;
    }

    static String clean(String text, int max) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String stripped = text.strip();
        if (stripped.length() > max) {
            throw WorkflowException.invalid("Keep the text under " + max + " characters.");
        }
        return stripped;
    }

    private static BigDecimal total(List<Item> items) {
        BigDecimal total = items.stream().map(Item::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        if (total.compareTo(MAX_TOTAL) > 0) {
            throw WorkflowException.invalid("The request total is too large.");
        }
        return total;
    }

    private static List<Item> validate(RequestForm form) {
        require(clean(form.getTitle(), 150) != null, "Enter a title.");
        require(clean(form.getJustification(), 2000) != null, "Enter a justification.");
        List<Item> items = new ArrayList<>();
        for (RequestForm.Line line : form.getItems()) {
            if (line == null || (clean(line.getDescription(), 500) == null && line.getQuantity() == null
                    && line.getUnitPrice() == null)) {
                continue; // blank row left in the form
            }
            int no = items.size() + 1;
            require(clean(line.getDescription(), 500) != null, "Line " + no + ": enter a description.");
            require(clean(line.getUnit(), 20) != null, "Line " + no + ": enter a unit.");
            require(number(line.getQuantity(), "0.01", "99999999.99"),
                    "Line " + no + ": quantity must be above 0, with at most 2 decimals.");
            require(number(line.getUnitPrice(), "0.00", "9999999999.99"),
                    "Line " + no + ": unit price must be 0 or more, with at most 2 decimals.");
            items.add(new Item(no, line.getDescription().strip(), line.getQuantity(), line.getUnit().strip(),
                    line.getUnitPrice()));
        }
        require(!items.isEmpty(), "Add at least one line item.");
        require(items.size() <= MAX_LINES, "A request can have at most " + MAX_LINES + " lines.");
        return items;
    }

    private static boolean number(BigDecimal value, String min, String max) {
        return value != null && value.stripTrailingZeros().scale() <= 2
                && value.compareTo(new BigDecimal(min)) >= 0 && value.compareTo(new BigDecimal(max)) <= 0;
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw WorkflowException.invalid(message);
        }
    }
}
