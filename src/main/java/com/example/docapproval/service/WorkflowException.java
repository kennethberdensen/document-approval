package com.example.docapproval.service;

/** A rejected operation, with the HTTP status that describes why. */
public class WorkflowException extends RuntimeException {
    private final int status;

    private WorkflowException(int status, String message) {
        super(message);
        this.status = status;
    }

    public static WorkflowException invalid(String message) { return new WorkflowException(400, message); }
    public static WorkflowException forbidden(String message) { return new WorkflowException(403, message); }
    public static WorkflowException notFound() { return new WorkflowException(404, "Request not found."); }
    public static WorkflowException conflict(String message) { return new WorkflowException(409, message); }

    public int getStatus() { return status; }
}
