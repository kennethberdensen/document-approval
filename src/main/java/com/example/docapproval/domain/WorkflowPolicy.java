package com.example.docapproval.domain;

import java.util.Objects;

/** Who may do what. Pure functions, so the rules can be tested without a database. */
public final class WorkflowPolicy {
    private WorkflowPolicy() {}

    public static boolean canCreate(User user) {
        return user.role() == Role.EMPLOYEE || user.role() == Role.MANAGER;
    }

    public static boolean isOwner(User user, PurchaseRequest request) {
        return Objects.equals(user.id(), request.getRequesterId());
    }

    public static boolean canView(User user, PurchaseRequest request) {
        if (isOwner(user, request)) {
            return true;
        }
        if (request.getRoundNo() == 0) {
            return false; // never submitted: private to its author
        }
        return switch (user.role()) {
            case MANAGER -> Objects.equals(user.departmentId(), request.getDepartmentId());
            case FINANCE, DIRECTOR, ADMIN -> true;
            case EMPLOYEE -> false;
        };
    }

    public static boolean canEdit(User user, PurchaseRequest request) {
        return isOwner(user, request) && request.getStatus().isEditable();
    }

    /** Whether the user may approve or return the given pending step. */
    public static boolean canDecide(User user, PurchaseRequest request, Step step) {
        if (request.getStatus() != Status.SUBMITTED || step == null || step.status() != StepStatus.PENDING) {
            return false;
        }
        if (isOwner(user, request) || user.role() != step.role()) {
            return false; // nobody approves their own request
        }
        return step.role() != Role.MANAGER || Objects.equals(user.departmentId(), request.getDepartmentId());
    }

    public static boolean canPrint(User user, PurchaseRequest request) {
        return request.getStatus().isPrintable()
                && (isOwner(user, request) || user.role() == Role.FINANCE || user.role() == Role.ADMIN);
    }
}
