package luiz.calendarweater.conta;

import luiz.calendarweater.IntegracaoPostgres;
import luiz.calendarweater.conta.dto.TokensResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.KeyGenerator;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AutenticacaoTest extends IntegracaoPostgres {

    private static final String SENHA = "exemplo de senha local";
    private static final String ME = "/api/contas/me";
    private static final String FUSO = ME + "/fuso-horario";
    private final String email = UUID.randomUUID() + "@example.org";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate banco;
    @Autowired JwtDecoder decoder;
    @Autowired JwtEncoder encoder;

    private ResultActions enviar(MockHttpServletRequestBuilder pedido, Map<String, String> corpo) throws Exception {
        return mvc.perform(pedido.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(corpo)));
    }

    private ResultActions cadastrar() throws Exception {
        return enviar(post("/api/contas"), Map.of("nome", "Ana", "email", "  " + email.toUpperCase() + " ",
                "senha", SENHA));
    }

    private ResultActions entrar(String usuario, String senha) throws Exception {
        return enviar(post("/api/auth/login"), Map.of("email", usuario, "senha", senha));
    }

    private TokensResponse tokens(ResultActions resultado) throws Exception {
        var resposta = resultado.andExpect(status().isOk()).andReturn().getResponse();
        return json.readValue(resposta.getContentAsByteArray(), TokensResponse.class);
    }

    private TokensResponse login() throws Exception {
        return tokens(entrar(" " + email + " ", SENHA));
    }

    private ResultActions renovar(TokensResponse par) throws Exception {
        return enviar(post("/api/auth/renovar"), Map.of("tokenRenovacao", par.tokenRenovacao()));
    }

    private MockHttpServletRequestBuilder autenticado(MockHttpServletRequestBuilder pedido, TokensResponse par) {
        return pedido.header("Authorization", "Bearer " + par.tokenAcesso());
    }

    private void rejeitaAmbos(TokensResponse par) throws Exception {
        mvc.perform(autenticado(get(ME), par)).andExpect(status().isUnauthorized());
        renovar(par).andExpect(status().isUnauthorized());
    }

    @Test
    void fusoComecaEmSaoPauloEPersisteAposNovoLogin() throws Exception {
        cadastrar().andExpect(status().isCreated()).andExpect(jsonPath("$.fusoHorario").value("America/Sao_Paulo"));
        var par = login();
        enviar(autenticado(put(FUSO), par), Map.of("fusoHorario", "Europe/Lisbon"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fusoHorario").value("Europe/Lisbon"));
        mvc.perform(autenticado(get(ME), login())).andExpect(status().isOk())
                .andExpect(jsonPath("$.fusoHorario").value("Europe/Lisbon"));
    }

    @Test
    void exigeAutenticacaoEFusoValido() throws Exception {
        enviar(put(FUSO), Map.of("fusoHorario", "UTC")).andExpect(status().isUnauthorized());
        cadastrar().andExpect(status().isCreated());
        var par = login();
        for (String valor : List.of("", "America/Inexistente", "+03:00")) {
            enviar(autenticado(put(FUSO), par), Map.of("fusoHorario", valor))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(autenticado(get(ME), par)).andExpect(jsonPath("$.fusoHorario").value("America/Sao_Paulo"));
    }

    @Test
    void conflitoComDiaInteiroMantemFusoAnterior() throws Exception {
        cadastrar().andExpect(status().isCreated());
        var par = login();
        var id = UUID.fromString(decoder.decode(par.tokenAcesso()).getSubject());
        banco.update("""
                INSERT INTO calendario.evento(conta_id, titulo, data_dia_inteiro, bloqueia_dia)
                VALUES (?, 'Reserva', '2026-12-28', true)
                """, id);
        // 01h UTC ainda é 22h do dia anterior em São Paulo.
        banco.update("""
                INSERT INTO calendario.evento(conta_id, titulo, inicio, fim, fuso_horario)
                VALUES (?, 'Reunião', '2026-12-28 01:00Z', '2026-12-28 02:00Z', 'UTC')
                """, id);
        enviar(autenticado(put(FUSO), par), Map.of("fusoHorario", "UTC"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.status").value(409));
        mvc.perform(autenticado(get(ME), par)).andExpect(jsonPath("$.fusoHorario").value("America/Sao_Paulo"));
        assertEquals("America/Sao_Paulo", banco.queryForObject("""
                SELECT fuso_bloqueio FROM calendario.evento WHERE conta_id = ? AND bloqueia_dia
                """, String.class, id));
    }

    @Test
    void cadastraNormalizaEAutenticaSemExporSegredos() throws Exception {
        cadastrar().andExpect(status().isCreated()).andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.senha").doesNotExist()).andExpect(jsonPath("$.senhaHash").doesNotExist());
        enviar(post("/api/contas"), Map.of("nome", "Ana", "email", email, "senha", SENHA))
                .andExpect(status().isConflict());
        var par = login();
        var jwt = decoder.decode(par.tokenAcesso());
        assertEquals(Duration.ofMinutes(15), Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt()));
        assertEquals(par.acessoExpiraEm(), jwt.getExpiresAt());
        var sessao = UUID.fromString(jwt.getClaimAsString("sid"));
        assertTrue(banco.queryForObject("""
                SELECT expira_em - criado_em = interval '720 hours'
                FROM calendario.sessao WHERE id = ?
                """, Boolean.class, sessao));
        var id = UUID.fromString(jwt.getSubject());
        assertTrue(banco.queryForObject("""
                SELECT senha_hash <> ? AND refresh_token_hash <> ? FROM calendario.conta c
                JOIN calendario.sessao s ON s.conta_id = c.id WHERE c.id = ?
                """, Boolean.class, SENHA, par.tokenRenovacao(), id));
        mvc.perform(autenticado(get(ME), par)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.fusoHorario").value("America/Sao_Paulo"))
                .andExpect(jsonPath("$.senhaHash").doesNotExist());
    }

    @Test
    void exigeDadosValidosEProtegeRotaPrivada() throws Exception {
        enviar(post("/api/contas"), Map.of("nome", "Ana", "email", email, "senha", "curta"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        mvc.perform(get(ME)).andExpect(status().isUnauthorized());
        mvc.perform(get(ME).header("Authorization", "Bearer token.invalido"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void renovaUmaUnicaVezSemEstenderSessao() throws Exception {
        cadastrar().andExpect(status().isCreated());
        var anterior = login();
        var novo = tokens(renovar(anterior));
        assertNotEquals(anterior.tokenRenovacao(), novo.tokenRenovacao());
        assertNotEquals(anterior.tokenAcesso(), novo.tokenAcesso());
        assertEquals(anterior.sessaoExpiraEm(), novo.sessaoExpiraEm());
        renovar(anterior).andExpect(status().isUnauthorized());
        mvc.perform(autenticado(get(ME), novo)).andExpect(status().isOk());
    }

    @Test
    void duasRenovacoesConcorrentesTemUmUnicoSucesso() throws Exception {
        cadastrar().andExpect(status().isCreated());
        var par = login();
        var largada = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<Integer> tentativa = () -> {
                largada.await();
                return renovar(par).andReturn().getResponse().getStatus();
            };
            var primeira = executor.submit(tentativa);
            var segunda = executor.submit(tentativa);
            largada.countDown();
            assertEquals(List.of(200, 401), List.of(primeira.get(), segunda.get()).stream().sorted().toList());
        }
    }

    @Test
    void sairPreservaOutroDispositivoESairDeTodosEncerraTodos() throws Exception {
        cadastrar().andExpect(status().isCreated());
        var celular = login();
        var computador = login();
        mvc.perform(autenticado(post("/api/auth/sair"), celular)).andExpect(status().isNoContent());
        rejeitaAmbos(celular);
        mvc.perform(autenticado(get(ME), computador)).andExpect(status().isOk());
        var novoCelular = login();
        mvc.perform(autenticado(post("/api/auth/sair-todos"), computador)).andExpect(status().isNoContent());
        rejeitaAmbos(computador);
        rejeitaAmbos(novoCelular);
    }

    @Test
    void trocarSenhaExigeSenhaAtualERevogaTodasAsSessoes() throws Exception {
        cadastrar().andExpect(status().isCreated());
        var a = login();
        var b = login();
        String nova = "outra senha de teste";
        enviar(autenticado(put(ME + "/senha"), a), Map.of("senhaAtual", "errada", "novaSenha", nova))
                .andExpect(status().isUnauthorized());
        enviar(autenticado(put(ME + "/senha"), a), Map.of("senhaAtual", SENHA, "novaSenha", nova))
                .andExpect(status().isNoContent());
        rejeitaAmbos(a);
        rejeitaAmbos(b);
        entrar(email, SENHA).andExpect(status().isUnauthorized());
        entrar(email, nova).andExpect(status().isOk());
    }

    @Test
    void desativarRevogaSessoesELoginNaoInformaSeContaExiste() throws Exception {
        cadastrar().andExpect(status().isCreated());
        var a = login();
        var b = login();
        var erro = jsonPath("$.detail").value("Credenciais inválidas.");
        entrar(email, "errada").andExpect(status().isUnauthorized()).andExpect(erro);
        entrar("inexistente@example.org", SENHA).andExpect(status().isUnauthorized()).andExpect(erro);
        enviar(autenticado(post(ME + "/desativar"), a), Map.of("senhaAtual", SENHA))
                .andExpect(status().isNoContent());
        rejeitaAmbos(a);
        rejeitaAmbos(b);
        entrar(email, SENHA).andExpect(status().isUnauthorized()).andExpect(erro);
    }

    @Test
    void limitaAcessoAoFimDaSessaoERejeitaSessaoExpirada() throws Exception {
        cadastrar().andExpect(status().isCreated());
        var par = login();
        var sessao = UUID.fromString(decoder.decode(par.tokenAcesso()).getClaimAsString("sid"));
        banco.update("UPDATE calendario.sessao SET expira_em = now() + interval '2 minutes' WHERE id = ?", sessao);
        var novo = tokens(renovar(par));
        assertEquals(novo.sessaoExpiraEm().getEpochSecond(), novo.acessoExpiraEm().getEpochSecond());
        banco.update("""
                UPDATE calendario.sessao SET criado_em = now() - interval '31 days',
                expira_em = now() - interval '1 day' WHERE id = ?
                """, sessao);
        rejeitaAmbos(novo);
    }

    @Test
    void rejeitaJwtComMesmosDadosAssinadoPorOutraChave() throws Exception {
        cadastrar().andExpect(status().isCreated());
        var original = decoder.decode(login().tokenAcesso());
        var outraChave = KeyGenerator.getInstance("HmacSHA256").generateKey();
        var outroEncoder = NimbusJwtEncoder.withSecretKey(outraChave).algorithm(MacAlgorithm.HS256).build();
        var claims = JwtClaimsSet.builder().claims(c -> c.putAll(original.getClaims())).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        var token = outroEncoder.encode(JwtEncoderParameters.from(header, claims));
        mvc.perform(get(ME).header("Authorization", "Bearer " + token.getTokenValue()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void contaInativaBloqueiaAcessoERenovacaoMesmoComSessaoValida() throws Exception {
        cadastrar().andExpect(status().isCreated());
        var par = login();
        banco.update("UPDATE calendario.conta SET ativo = false WHERE email = ?", email);
        rejeitaAmbos(par);
    }

    @Test
    void rejeitaAcessoExpiradoEmissorPublicoOuContaIncorretos() throws Exception {
        cadastrar().andExpect(status().isCreated());
        var par = login();
        var jwt = decoder.decode(par.tokenAcesso());
        var original = jwt.getClaims();
        var alteracoes = List.of(
                JwtClaimsSet.builder().claims(c -> c.putAll(original))
                        .issuedAt(Instant.now().minusSeconds(901)).expiresAt(Instant.now().minusSeconds(1)),
                JwtClaimsSet.builder().claims(c -> c.putAll(original)).issuer("https://outro.example.org"),
                JwtClaimsSet.builder().claims(c -> c.putAll(original)).audience(List.of("outro")),
                JwtClaimsSet.builder().claims(c -> c.putAll(original)).subject(UUID.randomUUID().toString()));
        for (var claims : alteracoes) {
            var header = JwsHeader.with(MacAlgorithm.HS256).build();
            var token = encoder.encode(JwtEncoderParameters.from(header, claims.build()));
            mvc.perform(get(ME).header("Authorization", "Bearer " + token.getTokenValue()))
                    .andExpect(status().isUnauthorized());
        }
        renovar(par).andExpect(status().isOk());
    }
}
