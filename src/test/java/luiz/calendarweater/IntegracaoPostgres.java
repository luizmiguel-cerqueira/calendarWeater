package luiz.calendarweater;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.security.SecureRandom;
import java.util.Base64;

@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(IntegracaoPostgres.BancoTeste.class)
public abstract class IntegracaoPostgres {

    @TestConfiguration(proxyBeanMethods = false)
    static class BancoTeste {
        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:19-alpine");
        }
    }

    @DynamicPropertySource
    static void chaveDeTeste(DynamicPropertyRegistry propriedades) {
        var chave = new byte[32];
        new SecureRandom().nextBytes(chave);
        propriedades.add("calendario.jwt.chave", () -> Base64.getEncoder().encodeToString(chave));
    }
}
