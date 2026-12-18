package br.com.contas;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:webauth;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "contas.api-token=mobile-test",
    "contas.username=admin",
    "contas.password=126456"
})
@AutoConfigureMockMvc
class WebAuthenticationIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @Test void browserLoginRetainsSessionAndCsrfAndMobileTokenStillWorks() throws Exception {
        mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());

        MvcResult csrfResponse = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        MockHttpSession session = (MockHttpSession) csrfResponse.getRequest().getSession(false);
        JsonNode csrf = json.readTree(csrfResponse.getResponse().getContentAsString());

        mvc.perform(post("/api/auth/login").session(session)
                .header(csrf.get("headerName").asText(), csrf.get("token").asText())
                .contentType("application/json").content("{\"username\":\"admin\",\"password\":\"incorreta\"}"))
            .andExpect(status().isUnauthorized());

        mvc.perform(post("/api/auth/login").session(session)
                .header(csrf.get("headerName").asText(), csrf.get("token").asText())
                .contentType("application/json").content("{\"username\":\"admin\",\"password\":\"126456\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.user").value("admin"));
        mvc.perform(get("/api/me").session(session))
            .andExpect(status().isOk()).andExpect(jsonPath("$.user").value("admin"));

        MvcResult newCsrfResponse = mvc.perform(get("/api/auth/csrf").session(session)).andExpect(status().isOk()).andReturn();
        JsonNode newCsrf = json.readTree(newCsrfResponse.getResponse().getContentAsString());
        mvc.perform(post("/api/accounts").session(session)
                .header(newCsrf.get("headerName").asText(), newCsrf.get("token").asText())
                .contentType("application/json")
                .content("{\"name\":\"Conta\",\"type\":\"CHECKING\",\"initialBalance\":0,\"includeInTotal\":true,\"archived\":false}"))
            .andExpect(status().isCreated());

        mvc.perform(get("/api/me").header("Authorization", "Bearer mobile-test"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.user").value("local"));
    }
}
