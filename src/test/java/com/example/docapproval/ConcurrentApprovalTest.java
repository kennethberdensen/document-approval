package com.example.docapproval;

import com.example.docapproval.domain.Status;
import com.example.docapproval.domain.User;
import com.example.docapproval.service.WorkflowException;
import org.junit.jupiter.api.RepeatedTest;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

class ConcurrentApprovalTest extends IntegrationTest {

    /** Two managers of the same department decide at the same moment: exactly one decision counts. */
    @RepeatedTest(15)
    void onlyOneOfTwoSimultaneousDecisionsWins() throws Exception {
        long id = submitted("1500.00"); // manager, then finance
        int seen = version(id);
        User ben = user("ben"), bea = user("bea");
        CountDownLatch start = new CountDownLatch(1);
        int succeeded = 0;
        int refused = 0;
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<?> approve = pool.submit(() -> {
                start.await();
                service.approve(ben, id, seen, null);
                return null;
            });
            Future<?> reject = pool.submit(() -> {
                start.await();
                service.sendBack(bea, id, seen, "Not this quarter");
                return null;
            });
            start.countDown();
            for (Future<?> result : new Future<?>[] {approve, reject}) {
                try {
                    result.get();
                    succeeded++;
                } catch (java.util.concurrent.ExecutionException e) {
                    assertThat(e.getCause()).isInstanceOfSatisfying(WorkflowException.class,
                            w -> assertThat(w.getStatus()).isEqualTo(409));
                    refused++;
                }
            }
        }
        assertThat(succeeded).isOne();
        assertThat(refused).isOne();
        assertThat(requests.audit(id)).hasSize(3); // created, submitted, one decision
        assertThat(load(id).getStatus()).isIn(Status.SUBMITTED, Status.RETURNED);
        assertThat(version(id)).isEqualTo(seen + 1);
    }
}
