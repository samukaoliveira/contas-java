package br.com.contas;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={
    "spring.datasource.url=jdbc:h2:mem:isolationlocal;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "contas.api-token=local-test",
    "contas.spaces-json=[{\"id\":\"familia\",\"url\":\"jdbc:h2:mem:isolationfamily;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1\",\"username\":\"sa\",\"password\":\"\",\"members\":[{\"user\":\"ana\",\"token\":\"ana-test\"}]}]"
})
@AutoConfigureMockMvc
class WorkspaceIsolationTest {
    @Autowired MockMvc mvc;
    @Test void differentSpacesCannotReadOrModifyEachOther() throws Exception {
        mvc.perform(post("/api/accounts").header("Authorization","Bearer ana-test").header("X-Contas-Space","familia")
            .contentType("application/json").content("""
                {"name":"Conta da Ana","type":"CHECKING","initialBalance":100,"includeInTotal":true,"archived":false}
                """)).andExpect(status().isCreated());
        mvc.perform(get("/api/accounts").header("Authorization","Bearer local-test"))
            .andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(get("/api/accounts").header("Authorization","Bearer local-test").header("X-Contas-Space","familia"))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/accounts").header("Authorization","Bearer ana-test").header("X-Contas-Space","familia"))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].name").value("Conta da Ana"));
        mvc.perform(get("/api/me").header("Authorization","Bearer ana-test"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.space").value("familia"));
    }
}
