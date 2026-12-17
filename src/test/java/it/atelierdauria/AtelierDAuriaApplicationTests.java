package it.atelierdauria;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@SpringBootTest(properties = {
    "AZURE_SQL_HOST=test.invalid",
    "AZURE_SQL_DATABASE=test",
    "AZURE_SQL_USERNAME=",
    "AZURE_SQL_PASSWORD=",
    "spring.sql.init.mode=never"
})
@AutoConfigureMockMvc
class AtelierDAuriaApplicationTests {
    @Autowired
    MockMvc mockMvc;

    @Test
    void configuresSpringJdbc(@Autowired JdbcTemplate jdbc) {
        assertThat(jdbc.getDataSource()).isNotNull();
    }

    @Test
    void proteggeIlProfiloDalleRichiesteSenzaAutenticazione() throws Exception {
        mockMvc.perform(get("/api/utenti/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/vnd.api+json"));
    }

    @Test
    void negaLaDisattivazioneDelProfiloClienteAgliAmministratori() throws Exception {
        mockMvc.perform(delete("/api/utenti/me").with(user("amministratore").roles("AMMINISTRATORE")).with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith("application/vnd.api+json"));
    }
}
