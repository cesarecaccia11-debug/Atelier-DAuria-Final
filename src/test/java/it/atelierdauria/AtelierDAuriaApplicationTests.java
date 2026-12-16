package it.atelierdauria;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
    "AZURE_SQL_HOST=test.invalid",
    "AZURE_SQL_DATABASE=test",
    "AZURE_SQL_USERNAME=",
    "AZURE_SQL_PASSWORD=",
    "spring.sql.init.mode=never"
})
class AtelierDAuriaApplicationTests {
    @Test
    void configuresSpringJdbc(@Autowired JdbcTemplate jdbc) {
        assertThat(jdbc.getDataSource()).isNotNull();
    }
}
