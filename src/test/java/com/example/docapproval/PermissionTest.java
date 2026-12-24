package com.example.docapproval;

import com.example.docapproval.domain.PrintMethod;
import com.example.docapproval.service.WorkflowException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PermissionTest extends IntegrationTest {

    @Test
    void draftsArePrivateToTheirAuthor() {
        long id = draft("ana", "500.00");
        for (String other : new String[] {"ben", "carlo", "fe", "admin"}) {
            assertThat(service.visibleTo(user(other))).isEmpty();
            assertStatus(404, () -> service.get(user(other), id));
        }
        assertThat(service.visibleTo(user("ana"))).hasSize(1);
    }

    @Test
    void submittedRequestsAreVisibleToTheDepartmentManagerAndOversightRoles() {
        long id = submitted("500.00");
        assertThat(service.get(user("ben"), id)).isNotNull();
        assertThat(service.get(user("fe"), id)).isNotNull();
        assertThat(service.get(user("admin"), id)).isNotNull();
        assertStatus(404, () -> service.get(user("dina"), id));
        assertStatus(404, () -> service.get(user("carlo"), id));
    }

    @Test
    void onlyTheRightRoleInTheRightDepartmentCanApprove() {
        long id = submitted("500.00");
        assertStatus(404, () -> approve("dina", id));
        assertStatus(403, () -> approve("fe", id));
        assertStatus(403, () -> approve("admin", id));
        assertThat(service.awaiting(user("ben"))).hasSize(1);
        assertThat(service.awaiting(user("fe"))).isEmpty();
    }

    @Test
    void nobodyApprovesTheirOwnRequest() {
        long id = draft("ben", "500.00");
        service.submit(user("ben"), id, version(id));
        assertStatus(403, () -> approve("ben", id));
        approve("bea", id);
    }

    @Test
    void financeAndAuditorsCannotRaiseRequests() {
        assertStatus(403, () -> draft("fe", "1.00"));
        assertStatus(403, () -> draft("admin", "1.00"));
    }

    @Test
    void printingNeedsAnApprovedRequestAndAPrintingRole() {
        long pending = submitted("500.00");
        assertStatus(403, () -> printing.issue(user("ana"), pending, PrintMethod.DOWNLOAD, null, null));
        approve("ben", pending);
        assertStatus(403, () -> printing.issue(user("ben"), pending, PrintMethod.DOWNLOAD, null, null));
        assertThat(load(pending).getPrintCount()).isZero();
        printing.issue(user("fe"), pending, PrintMethod.DOWNLOAD, null, null);
        assertThat(load(pending).getPrintCount()).isOne();
    }

    private static void assertStatus(int status, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(WorkflowException.class,
                e -> assertThat(e.getStatus()).isEqualTo(status));
    }
}
