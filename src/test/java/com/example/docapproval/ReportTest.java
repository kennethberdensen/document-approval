package com.example.docapproval;

import com.example.docapproval.domain.PrintMethod;
import com.example.docapproval.report.RequestReport;
import com.example.docapproval.report.Watermark;
import com.example.docapproval.service.RequestForm;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import net.sf.jasperreports.engine.JRPrintImage;
import net.sf.jasperreports.engine.JasperPrint;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReportTest extends IntegrationTest {

    @Autowired RequestReport report;

    @Test
    void longRequestsRunOverSeveralNumberedPagesWithoutLosingLines() throws IOException {
        long id = service.create(user("ana"), form("10.00", 120));
        List<String> pages = pages(printing.preview(user("ana"), id));

        assertThat(pages).hasSizeGreaterThanOrEqualTo(3);
        for (int i = 0; i < pages.size(); i++) {
            assertThat(pages.get(i)).contains("Page " + (i + 1) + " of").contains(load(id).getRequestNo());
        }
        assertThat(pages.get(1)).contains("continued").contains("Description").contains("Unit price");
        String all = String.join("\n", pages);
        for (int line = 1; line <= 120; line++) {
            assertThat(all).contains("Item number " + line);
        }
        assertThat(all).contains("1,200.00");
    }

    @Test
    void eachKindOfCopyIsLabelled() throws IOException {
        long id = draft("ana", "500.00");
        assertThat(pages(printing.preview(user("ana"), id)).get(0)).contains("NOT AN OFFICIAL COPY");

        service.submit(user("ana"), id, version(id));
        approve("ben", id);
        assertThat(pages(printing.issue(user("ana"), id, PrintMethod.DOWNLOAD, null, null).pdf()).get(0))
                .contains("ORIGINAL").contains("Ben Okafor").doesNotContain("REPRINT");
        assertThat(pages(printing.issue(user("ana"), id, PrintMethod.DOWNLOAD, null, "Lost").pdf()).get(0))
                .contains("REPRINT #1");
    }

    @Test
    void theFontIsEmbeddedSoThatAccentedAndNonLatinTextSurvives() throws IOException {
        RequestForm form = form("10.00", 1);
        form.setTitle("Peña, Ångström, Ωμέγα, Привет");
        long id = service.create(user("ana"), form);
        byte[] pdf = printing.preview(user("ana"), id);

        assertThat(pages(pdf).get(0)).contains("Peña, Ångström, Ωμέγα, Привет");
        assertThat(new String(pdf, StandardCharsets.ISO_8859_1)).contains("DejaVuSans").contains("/FontFile2");
    }

    @Test
    void theWatermarkIsOnEveryPageAndAbsentFromTheOriginal() throws Exception {
        long id = service.create(user("ana"), form("10.00", 80));
        assertThat(watermarks(fill(id, "DRAFT"))).hasSizeGreaterThan(1).containsOnly("DRAFT");
        assertThat(watermarks(fill(id, null))).isEmpty();
    }

    private JasperPrint fill(long id, String watermark) throws Exception {
        return report.fill(load(id), requests.items(id), requests.steps(id),
                new RequestReport.Copy("TEST", watermark, "Tester", LocalDateTime.now()));
    }

    /** One entry per page that carries a watermark. */
    private static List<String> watermarks(JasperPrint print) {
        List<String> found = new ArrayList<>();
        print.getPages().forEach(page -> page.getElements().stream()
                .filter(e -> e instanceof JRPrintImage image && image.getRenderer() instanceof Watermark)
                .forEach(e -> found.add(((Watermark) ((JRPrintImage) e).getRenderer()).getText())));
        return found;
    }

    private static List<String> pages(byte[] pdf) throws IOException {
        PdfReader reader = new PdfReader(pdf);
        PdfTextExtractor extractor = new PdfTextExtractor(reader);
        List<String> pages = new ArrayList<>();
        for (int page = 1; page <= reader.getNumberOfPages(); page++) {
            pages.add(extractor.getTextFromPage(page));
        }
        reader.close();
        return pages;
    }
}
