package com.example.docapproval;

import com.example.docapproval.domain.PurchaseRequest;
import com.example.docapproval.domain.User;
import com.example.docapproval.repo.RequestMapper;
import com.example.docapproval.repo.UserMapper;
import com.example.docapproval.service.PrintService;
import com.example.docapproval.service.RequestForm;
import com.example.docapproval.service.RequestService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@SpringBootTest
@ActiveProfiles("test")
public abstract class IntegrationTest {

    @Autowired protected RequestService service;
    @Autowired protected PrintService printing;
    @Autowired protected RequestMapper requests;
    @Autowired protected UserMapper users;
    @Autowired protected JdbcTemplate jdbc;

    @BeforeEach
    void clearRequests() {
        for (String table : List.of("audit_event", "print_job", "request_step", "request_item", "purchase_request")) {
            jdbc.update("DELETE FROM " + table);
        }
    }

    protected User user(String username) {
        return users.findByUsername(username);
    }

    protected static RequestForm form(String unitPrice, int lines) {
        RequestForm form = new RequestForm();
        form.setTitle("Test purchase");
        form.setJustification("Needed for the test.");
        List<RequestForm.Line> items = new ArrayList<>();
        for (int i = 1; i <= lines; i++) {
            items.add(new RequestForm.Line("Item number " + i, BigDecimal.ONE, "pc", new BigDecimal(unitPrice)));
        }
        form.setItems(items);
        return form;
    }

    protected long draft(String username, String total) {
        return service.create(user(username), form(total, 1));
    }

    protected PurchaseRequest load(long id) {
        return requests.find(id);
    }

    protected int version(long id) {
        return load(id).getVersion();
    }

    protected long submitted(String total) {
        long id = draft("ana", total);
        service.submit(user("ana"), id, version(id));
        return id;
    }

    protected void approve(String username, long id) {
        service.approve(user(username), id, version(id), null);
    }

    protected long approved() {
        long id = submitted("500.00");
        approve("ben", id);
        return id;
    }
}
