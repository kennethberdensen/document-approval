package com.example.docapproval;

import com.example.docapproval.domain.PrintJob;
import com.example.docapproval.domain.PrintMethod;
import com.example.docapproval.report.RequestReport;
import com.example.docapproval.service.PrintService;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

class PrintCountingTest extends IntegrationTest {

    @MockitoSpyBean RequestReport report;

    @Test
    void theFirstCopyIsTheOriginalAndLaterOnesAreNumberedReprintsWithAReason() {
        long id = approved();
        PrintService.IssuedCopy first = printing.issue(user("ana"), id, PrintMethod.DOWNLOAD, "ignored", null);
        assertThat(first.copyLabel()).isEqualTo("ORIGINAL");

        assertThatThrownBy(() -> printing.issue(user("ana"), id, PrintMethod.DOWNLOAD, null, " "))
                .hasMessageContaining("reason");
        PrintService.IssuedCopy second = printing.issue(user("fe"), id, PrintMethod.QZ, "Front desk", "Paper jam");
        assertThat(second.copyLabel()).isEqualTo("REPRINT #1");
        assertThat(second.fileName()).endsWith("-reprint-1.pdf");

        assertThat(load(id).getPrintCount()).isEqualTo(2);
        assertThat(requests.printJobs(id)).extracting(PrintJob::copyNo).containsExactly(1, 2);
        assertThat(requests.printJobs(id).get(0).printerName()).isNull();
        assertThat(requests.printJobs(id).get(1).printerName()).isEqualTo("Front desk");
        assertThat(requests.audit(id).getLast().action()).isEqualTo("REPRINTED");
    }

    @Test
    void previewsAreNotCounted() {
        long id = approved();
        printing.preview(user("ana"), id);
        printing.preview(user("ben"), id);
        assertThat(load(id).getPrintCount()).isZero();
        assertThat(requests.printJobs(id)).isEmpty();
    }

    @Test
    void noNumberIsUsedUpWhenTheDocumentCannotBeProduced() {
        long id = approved();
        doThrow(new IllegalStateException("boom")).when(report).render(any(), any(), any(), any());
        assertThatThrownBy(() -> printing.issue(user("ana"), id, PrintMethod.DOWNLOAD, null, null))
                .hasMessage("boom");
        assertThat(load(id).getPrintCount()).isZero();
        assertThat(requests.printJobs(id)).isEmpty();
        assertThat(requests.audit(id)).extracting(e -> e.action()).doesNotContain("PRINTED");
    }

    @Test
    void simultaneousPrintsGetDistinctConsecutiveNumbers() throws Exception {
        long id = approved();
        int threads = 8;
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            var ana = user("ana");
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                Callable<Integer> task = () -> {
                    start.await();
                    return printing.issue(ana, id, PrintMethod.DOWNLOAD, null, "Concurrent").copyNo();
                };
                results.add(pool.submit(task));
            }
            start.countDown();
            List<Integer> numbers = new ArrayList<>();
            for (Future<Integer> result : results) {
                numbers.add(result.get());
            }
            assertThat(numbers).containsExactlyInAnyOrderElementsOf(IntStream.rangeClosed(1, threads).boxed().toList());
        }
        assertThat(load(id).getPrintCount()).isEqualTo(threads);
        assertThat(requests.audit(id)).filteredOn(e -> e.action().equals("PRINTED")).hasSize(1);
    }
}
