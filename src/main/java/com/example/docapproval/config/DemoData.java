package com.example.docapproval.config;

import com.example.docapproval.domain.PrintMethod;
import com.example.docapproval.domain.User;
import com.example.docapproval.repo.UserMapper;
import com.example.docapproval.service.PrintService;
import com.example.docapproval.service.RequestForm;
import com.example.docapproval.service.RequestService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/**
 * On first start: gives the seeded users their password, and creates sample requests by going
 * through the same services as the screens, so their audit trails are real.
 */
@Component
public class DemoData implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoData.class);

    private final UserMapper users;
    private final PasswordEncoder encoder;
    private final RequestService requests;
    private final PrintService printing;
    private final String password;
    private final boolean sampleRequests;

    public DemoData(UserMapper users, PasswordEncoder encoder, RequestService requests, PrintService printing,
                    @Value("${app.demo-password}") String password, @Value("${app.demo-data}") boolean sampleRequests) {
        this.users = users;
        this.encoder = encoder;
        this.requests = requests;
        this.printing = printing;
        this.password = password;
        this.sampleRequests = sampleRequests;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<User> missing = users.findAll().stream().filter(u -> u.passwordHash() == null).toList();
        if (!missing.isEmpty()) {
            if (password.length() < 8) {
                log.warn("DEMO_PASSWORD is not set (8+ characters); {} user(s) cannot sign in yet.", missing.size());
            } else {
                missing.forEach(u -> users.setPasswordIfMissing(u.id(), encoder.encode(password)));
            }
        }
        if (sampleRequests && requests.visibleTo(user("admin")).isEmpty() && requests.visibleTo(user("ana")).isEmpty()) {
            createSamples();
        }
    }

    private User user(String username) {
        return users.findByUsername(username);
    }

    private void createSamples() {
        User ana = user("ana"), ben = user("ben"), fe = user("fe"), gio = user("gio"), carlo = user("carlo");

        requests.create(ana, form("Whiteboards for the planning room",
                "The current boards no longer wipe clean.",
                line("Magnetic whiteboard 120 x 90 cm", "2", "pc", "68.00"),
                line("Marker set, assorted colours", "4", "set", "7.50")));

        long waiting = requests.create(ana, form("Replacement barcode scanners",
                "Two scanners at the loading bay fail to read damaged labels.",
                line("Handheld 2D barcode scanner", "4", "pc", "189.00"),
                line("Charging cradle", "4", "pc", "42.00")));
        requests.submit(ana, waiting, version(ana, waiting));

        long atFinance = requests.create(carlo, form("Load testing laptops",
                "Needed to run load tests away from developer machines.",
                line("15-inch laptop, 32 GB RAM", "3", "pc", "1650.00")));
        requests.submit(carlo, atFinance, version(carlo, atFinance));
        User dina = user("dina");
        requests.approve(dina, atFinance, version(dina, atFinance), "Within the team budget.");

        long returned = requests.create(ana, form("Standing desks",
                "Requested by the team after the ergonomics review.",
                line("Electric standing desk", "6", "pc", "410.00")));
        requests.submit(ana, returned, version(ana, returned));
        requests.sendBack(ben, returned, version(ben, returned), "Please attach a second supplier quotation.");

        List<RequestForm.Line> many = new ArrayList<>(IntStream.rangeClosed(1, 62)
                .mapToObj(i -> line("Shelf bay " + i + ": heavy-duty shelving, uprights and four adjustable decks",
                        "1", "bay", "214.50"))
                .toList());
        many.add(line("Delivery and installation, including anchoring to the floor and removal of old racking",
                "1", "lot", "1800.00"));
        long longOne = requests.create(ana, form("Warehouse shelving refit",
                "Refit of the east aisle. One line per bay so that receiving can tick off each delivery.",
                many.toArray(RequestForm.Line[]::new)));
        requests.submit(ana, longOne, version(ana, longOne));
        requests.approve(ben, longOne, version(ben, longOne), "Matches the floor plan.");
        requests.approve(fe, longOne, version(fe, longOne), null);
        requests.approve(gio, longOne, version(gio, longOne), "Approved for this quarter.");

        long printed = requests.create(ana, form("First aid supplies",
                "Quarterly restock of the floor cabinets.",
                line("First aid kit, 25 person", "3", "kit", "54.00"),
                line("Instant cold pack", "20", "pc", "1.80")));
        requests.submit(ana, printed, version(ana, printed));
        requests.approve(ben, printed, version(ben, printed), null);
        printing.issue(ana, printed, PrintMethod.DOWNLOAD, null, null);

        log.info("Sample requests created.");
    }

    private int version(User user, long id) {
        return requests.get(user, id).getVersion();
    }

    private static RequestForm form(String title, String justification, RequestForm.Line... lines) {
        RequestForm form = new RequestForm();
        form.setTitle(title);
        form.setJustification(justification);
        form.setItems(List.of(lines));
        return form;
    }

    private static RequestForm.Line line(String description, String quantity, String unit, String price) {
        return new RequestForm.Line(description, new BigDecimal(quantity), unit, new BigDecimal(price));
    }
}
