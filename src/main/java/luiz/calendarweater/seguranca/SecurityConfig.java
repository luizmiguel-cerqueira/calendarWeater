package luiz.calendarweater.seguranca;

import jakarta.servlet.DispatcherType;
import luiz.calendarweater.api.ProblemasApi;
import luiz.calendarweater.conta.repository.SessaoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        String versao = "pbkdf2-v1";
        var encoder = new Pbkdf2PasswordEncoder("", 16, 600_000,
                Pbkdf2PasswordEncoder.SecretKeyFactoryAlgorithm.PBKDF2WithHmacSHA256);
        return new DelegatingPasswordEncoder(versao, Map.of(versao, encoder));
    }

    @Bean
    SecretKey chaveJwt(@Value("${calendario.jwt.chave}") String valor) {
        byte[] chave = Base64.getDecoder().decode(valor);
        if (chave.length < 32) {
            throw new IllegalStateException("A chave JWT precisa ter pelo menos 32 bytes.");
        }
        return new SecretKeySpec(chave, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey chave) {
        return NimbusJwtEncoder.withSecretKey(chave).algorithm(MacAlgorithm.HS256).build();
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey chave, SessaoRepository sessoes) {
        var decoder = NimbusJwtDecoder.withSecretKey(chave).macAlgorithm(MacAlgorithm.HS256).build();
        var tempo = new JwtTimestampValidator(Duration.ZERO);
        var erro = OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        decoder.setJwtValidator(jwt -> {
            if (jwt.getExpiresAt() == null || !jwt.getExpiresAt().isAfter(Instant.now())
                    || tempo.validate(jwt).hasErrors()
                    || !TokenService.EMISSOR.equals(jwt.getClaimAsString("iss"))
                    || jwt.getAudience() == null || !jwt.getAudience().contains(TokenService.PUBLICO)
                    || jwt.getSubject() == null || jwt.getClaimAsString("sid") == null) {
                return erro;
            }
            try {
                var conta = UUID.fromString(jwt.getSubject());
                var sessao = UUID.fromString(jwt.getClaimAsString("sid"));
                return sessoes.ativa(conta, sessao) ? OAuth2TokenValidatorResult.success() : erro;
            } catch (IllegalArgumentException ex) {
                return erro;
            }
        });
        return decoder;
    }

    @Bean
    SecurityFilterChain seguranca(HttpSecurity http, ObjectMapper json) throws Exception {
        AuthenticationEntryPoint naoAutorizado = (request, response, ex) -> {
            response.setStatus(401);
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            var problema = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Autenticação necessária ou expirada.");
            ProblemasApi.padronizar(problema, request);
            json.writeValue(response.getOutputStream(), problema);
        };
        return http
                // API sem cookies de autenticação. O cliente envia explicitamente o Bearer.
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(rotas -> rotas
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/agenda.css", "/agenda.js", "/serra.svg").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/contas", "/api/auth/login", "/api/auth/renovar").permitAll()
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().denyAll())
                .exceptionHandling(erros -> erros.authenticationEntryPoint(naoAutorizado))
                .oauth2ResourceServer(oauth -> oauth.authenticationEntryPoint(naoAutorizado)
                        .jwt(Customizer.withDefaults()))
                .build();
    }
}
