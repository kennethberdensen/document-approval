package com.example.docapproval;

import com.example.docapproval.domain.AuditEvent;
import com.example.docapproval.domain.PrintMethod;
import com.example.docapproval.domain.Role;
import com.example.docapproval.domain.Status;
import com.example.docapproval.domain.Step;
import com.example.docapproval.domain.StepStatus;
import com.example.docapproval.service.RequestForm;
import com.example.docapproval.service.WorkflowException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkflowTest extends IntegrationTest {

    @ParameterizedTest
    @CsvSource({"999.99,1", "1000.00,2", "9999.99,2", "10000.00,3"})
    void amountDecidesHowManyApprovalStepsAreRequired(String total, int steps) {
        long id = submitted(total);
        assertThat(requests.steps(id)).hasSize(steps);
    }

    @Test
    void goesFromDraftToPrintedThroughEveryStepInOrder() {
        long id = draft("ana", "25000.00");
        assertThat(load(id).getStatus()).isEqualTo(Status.DRAFT);
        assertThat(load(id).getRequestNo()).startsWith("PR-");

        service.submit(user("ana"), id, version(id));
        assertThat(service.currentStep(load(id)).role()).isEqualTo(Role.MANAGER);
        approve("ben", id);
        assertThat(load(id).getStatus()).isEqualTo(Status.SUBMITTED);
        approve("fe", id);
        approve("gio", id);
        assertThat(load(id).getStatus()).isEqualTo(Status.APPROVED);

        printing.issue(user("ana"), id, PrintMethod.DOWNLOAD, null, null);
        assertThat(load(id).getStatus()).isEqualTo(Status.PRINTED);
        assertThat(requests.audit(id)).extracting(AuditEvent::action)
                .containsExactly("CREATED", "SUBMITTED", "APPROVED", "APPROVED", "APPROVED", "PRINTED");
        assertThat(requests.audit(id)).extracting(AuditEvent::toStatus)
                .containsExactly(Status.DRAFT, Status.SUBMITTED, Status.SUBMITTED, Status.SUBMITTED,
                        Status.APPROVED, Status.PRINTED);
    }

    @Test
    void stepsCannotBeSkipped() {
        long id = submitted("25000.00");
        assertThatThrownBy(() -> approve("fe", id)).isInstanceOf(WorkflowException.class);
        assertThatThrownBy(() -> approve("gio", id)).isInstanceOf(WorkflowException.class);
    }

    @Test
    void rejectionReturnsTheRequestForCorrectionAndANewRound() {
        long id = submitted("1500.00");
        approve("ben", id);
        assertThatThrownBy(() -> service.sendBack(user("fe"), id, version(id), "  "))
                .hasMessageContaining("why");

        service.sendBack(user("fe"), id, version(id), "Wrong budget code");
        assertThat(load(id).getStatus()).isEqualTo(Status.RETURNED);

        RequestForm changes = form("800.00", 2);
        changes.setVersion(version(id));
        service.edit(user("ana"), id, changes);
        assertThat(load(id).getTotalAmount()).isEqualByComparingTo(new BigDecimal("1600.00"));
        service.submit(user("ana"), id, version(id));

        List<Step> steps = requests.steps(id);
        assertThat(steps).hasSize(4);
        assertThat(steps).extracting(Step::status).containsExactly(
                StepStatus.APPROVED, StepStatus.RETURNED, StepStatus.PENDING, StepStatus.PENDING);
        assertThat(service.currentStep(load(id)).roundNo()).isEqualTo(2);
    }

    @Test
    void submittedAndApprovedRequestsAreFrozen() {
        long id = submitted("500.00");
        RequestForm changes = form("1.00", 1);
        changes.setVersion(version(id));
        assertThatThrownBy(() -> service.edit(user("ana"), id, changes)).hasMessageContaining("Only the requester");
        assertThatThrownBy(() -> service.submit(user("ana"), id, version(id))).isInstanceOf(WorkflowException.class);
        approve("ben", id);
        assertThatThrownBy(() -> approve("bea", id)).isInstanceOf(WorkflowException.class);
    }

    @Test
    void aDecisionOnAStalePageIsRefused() {
        long id = draft("ana", "500.00");
        int seen = version(id);
        RequestForm changes = form("900.00", 1);
        changes.setVersion(seen);
        service.edit(user("ana"), id, changes);
        assertThatThrownBy(() -> service.submit(user("ana"), id, seen)).hasMessageContaining("Someone else changed");
    }

    @Test
    void invalidLinesAreRefusedAndNothingIsSaved() {
        RequestForm bad = form("1.00", 1);
        bad.getItems().get(0).setQuantity(new BigDecimal("0"));
        assertThatThrownBy(() -> service.create(user("ana"), bad)).hasMessageContaining("quantity");
        assertThatThrownBy(() -> service.create(user("ana"), form("1.001", 1))).hasMessageContaining("unit price");
        assertThatThrownBy(() -> service.create(user("ana"), form("1.00", 0))).hasMessageContaining("at least one");
        assertThat(requests.findAll()).isEmpty();
    }

    @Test
    void submissionFailsWhenOnlyTheRequesterCouldApprove() {
        long id = draft("dina", "500.00"); // Dina is Engineering's only manager
        assertThatThrownBy(() -> service.submit(user("dina"), id, version(id))).hasMessageContaining("other than you");
        assertThat(load(id).getStatus()).isEqualTo(Status.DRAFT);
        assertThat(requests.steps(id)).isEmpty();
    }
}
