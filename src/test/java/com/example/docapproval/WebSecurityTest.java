package com.example.docapproval;

import com.example.docapproval.config.AppPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WebSecurityTest extends IntegrationTest {

    @Autowired WebApplicationContext context;
    MockMvc mvc;

    @BeforeEach
    void mockMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private RequestPostProcessor as(String username) {
        return org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                .user(new AppPrincipal(user(username)));
    }

    @Test
    void anonymousVisitorsAreSentToSignIn() throws Exception {
        mvc.perform(get("/")).andExpect(redirectedUrlPattern("**/login"));
        mvc.perform(get("/qz/certificate")).andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void everyScreenRendersForTheRolesThatUseIt() throws Exception {
        long id = submitted("25000.00");
        for (String who : new String[] {"ana", "ben", "fe", "gio", "admin"}) {
            mvc.perform(get("/").with(as(who))).andExpect(status().isOk());
            mvc.perform(get("/requests/" + id).with(as(who))).andExpect(status().isOk())
                    .andExpect(content().string(containsString("Audit trail")));
        }
        approve("ben", id);
        approve("fe", id);
        approve("gio", id);
        mvc.perform(get("/requests/" + id).with(as("ana"))).andExpect(content().string(containsString("print-panel")));
        mvc.perform(get("/audit").with(as("admin"))).andExpect(status().isOk());
        mvc.perform(get("/requests/new").with(as("ana"))).andExpect(status().isOk());
        long draft = draft("ana", "5.00");
        mvc.perform(get("/requests/" + draft + "/edit").with(as("ana"))).andExpect(status().isOk());
    }

    @Test
    void hiddenRequestsAndTheAuditLogAreClosedToOthers() throws Exception {
        long id = draft("ana", "5.00");
        mvc.perform(get("/requests/" + id).with(as("carlo"))).andExpect(status().isNotFound());
        mvc.perform(get("/requests/" + id + "/preview.pdf").with(as("carlo"))).andExpect(status().isNotFound());
        mvc.perform(get("/audit").with(as("ana"))).andExpect(status().isForbidden());
    }

    @Test
    void stateChangesNeedTheCsrfToken() throws Exception {
        long id = draft("ana", "5.00");
        mvc.perform(post("/requests/" + id + "/submit").param("version", "" + version(id)).with(as("ana")))
                .andExpect(status().isForbidden());
    }

    @Test
    void aRefusedActionReturnsToTheRequestWithTheReason() throws Exception {
        long id = submitted("500.00");
        mvc.perform(post("/requests/" + id + "/approve").param("version", "" + version(id))
                        .with(as("ana")).with(csrf()))
                .andExpect(redirectedUrl("/requests/" + id))
                .andExpect(flash().attribute("error", "This request is not waiting for your decision."));
    }

    @Test
    void printingAnswersWithThePdfOrAJsonError() throws Exception {
        long id = approved();
        mvc.perform(post("/requests/" + id + "/print").param("method", "DOWNLOAD")
                        .accept(MediaType.APPLICATION_JSON).with(as("ben")).with(csrf()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").exists());
        mvc.perform(post("/requests/" + id + "/print").param("method", "DOWNLOAD")
                        .accept(MediaType.APPLICATION_JSON).with(as("ana")).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.copyLabel").value("ORIGINAL"))
                .andExpect(jsonPath("$.pdf").isNotEmpty());
    }

    @Test
    void qzSigningIsOffUntilAKeyIsConfigured() throws Exception {
        mvc.perform(get("/qz/certificate").with(as("ana"))).andExpect(status().isNotFound());
        mvc.perform(post("/qz/sign").contentType(MediaType.TEXT_PLAIN).content("x").with(as("ana")).with(csrf()))
                .andExpect(status().isNotFound());
    }
}
