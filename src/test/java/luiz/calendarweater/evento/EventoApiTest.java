package luiz.calendarweater.evento;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class EventoApiTest extends EventoIntegracao {
    private static final String HORARIO = """
            {"titulo":"Reunião","inicio":"2027-04-12T09:00:00-03:00","fim":"2027-04-12T10:00:00-03:00"}
            """;
    private static final String DIA = """
            {"titulo":"Aniversário","dataDiaInteiro":"2027-04-12","bloqueiaDia":false}
            """;
    private static final String DIA_RESERVADO = """
            {"titulo":"Viagem","dataDiaInteiro":"2027-04-12","bloqueiaDia":true}
            """;

    private ResultActions periodo(Conta conta, String inicio, String fim) throws Exception {
        return mvc.perform(conta.autorizar(get(EVENTOS).param("inicio", inicio).param("fim", fim)));
    }

    private void verificarEventoOculto(Conta leitor, String rota) throws Exception {
        mvc.perform(leitor.autorizar(get(rota))).andExpect(status().isNotFound());
        mvc.perform(leitor.autorizar(get(EVENTOS))).andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        periodo(leitor, "2027-04-12", "2027-04-12").andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {HORARIO, DIA, DIA_RESERVADO})
    void acessoComMesmoJwtAcompanhaConcessaoERevogacao(String corpo) throws Exception {
        var dono = entrar();
        var leitor = entrar();
        var evento = criar(dono, corpo);
        var privado = criar(dono, DIA);
        var rota = EVENTOS + "/" + evento.id();
        var permissao = rota + "/permissoes/" + leitor.id();

        verificarEventoOculto(leitor, rota);
        mvc.perform(dono.autorizar(put(permissao))).andExpect(status().isNoContent());

        mvc.perform(leitor.autorizar(get(rota))).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(evento.id().toString()))
                .andExpect(jsonPath("$.contaId").value(dono.id().toString()));
        mvc.perform(leitor.autorizar(get(EVENTOS))).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(evento.id().toString()));
        periodo(leitor, "2027-04-12", "2027-04-12").andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(evento.id().toString()));
        mvc.perform(leitor.autorizar(get(EVENTOS + "/" + privado.id()))).andExpect(status().isNotFound());
        enviar(leitor, put(rota), DIA).andExpect(status().isNotFound());
        mvc.perform(leitor.autorizar(delete(rota))).andExpect(status().isNotFound());
        mvc.perform(leitor.autorizar(put(rota + "/permissoes/" + dono.id()))).andExpect(status().isNotFound());

        mvc.perform(dono.autorizar(delete(permissao))).andExpect(status().isNoContent());
        verificarEventoOculto(leitor, rota);
        mvc.perform(dono.autorizar(get(rota))).andExpect(status().isOk())
                .andExpect(jsonPath("$.titulo").value(evento.titulo()));
    }

    @Test
    void leituraNaoReservaHorarioNemPermiteAlterarExcluirOuRepassar() throws Exception {
        var dono = entrar();
        var leitor = entrar();
        var terceiro = entrar();
        var evento = criar(dono, HORARIO);
        var rota = EVENTOS + "/" + evento.id();
        var permissao = rota + "/permissoes/" + leitor.id();
        var outraPermissao = rota + "/permissoes/" + terceiro.id();
        mvc.perform(dono.autorizar(put(permissao))).andExpect(status().isNoContent());
        mvc.perform(dono.autorizar(put(permissao))).andExpect(status().isNoContent());
        mvc.perform(leitor.autorizar(get(rota))).andExpect(status().isOk())
                .andExpect(jsonPath("$.compartilhadoComigo").value(true))
                .andExpect(jsonPath("$.ocupaHorario").value(false));
        enviar(leitor, put(rota), DIA).andExpect(status().isNotFound());
        mvc.perform(leitor.autorizar(delete(rota))).andExpect(status().isNotFound());
        mvc.perform(leitor.autorizar(put(outraPermissao))).andExpect(status().isNotFound());
        mvc.perform(terceiro.autorizar(get(rota))).andExpect(status().isNotFound());

        var proprio = criar(leitor, HORARIO);
        assertEquals(true, proprio.ocupaHorario());
        periodo(leitor, "2027-04-12", "2027-04-12").andExpect(jsonPath("$.length()").value(2));
        periodo(leitor, "2027-04-13", "2027-04-13").andExpect(jsonPath("$").isEmpty());
        enviar(dono, post(EVENTOS), HORARIO).andExpect(status().isConflict());

        mvc.perform(dono.autorizar(put(outraPermissao))).andExpect(status().isNoContent());
        mvc.perform(leitor.autorizar(delete(outraPermissao))).andExpect(status().isNotFound());
        mvc.perform(dono.autorizar(delete(permissao))).andExpect(status().isNoContent());
        mvc.perform(dono.autorizar(delete(permissao))).andExpect(status().isNoContent());
        mvc.perform(leitor.autorizar(get(rota))).andExpect(status().isNotFound());
        mvc.perform(terceiro.autorizar(get(rota))).andExpect(status().isOk());
        mvc.perform(leitor.autorizar(get(EVENTOS))).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(proprio.id().toString()));
    }

    @Test
    void diaInteiroCompartilhadoSoBloqueiaOProprietario() throws Exception {
        var dono = entrar();
        var leitor = entrar();
        var evento = criar(dono, DIA_RESERVADO);
        var rota = EVENTOS + "/" + evento.id() + "/permissoes/";
        mvc.perform(dono.autorizar(put(rota + dono.id()))).andExpect(status().isBadRequest());
        mvc.perform(dono.autorizar(put(rota + UUID.randomUUID()))).andExpect(status().isBadRequest());
        mvc.perform(dono.autorizar(put(rota + leitor.id()))).andExpect(status().isNoContent());
        mvc.perform(leitor.autorizar(get(EVENTOS))).andExpect(jsonPath("$[0].bloqueiaDia").value(true))
                .andExpect(jsonPath("$[0].ocupaHorario").value(false));
        criar(leitor, HORARIO);
        enviar(dono, post(EVENTOS), HORARIO).andExpect(status().isConflict());
    }

    @Test
    void listaSobreposicoesEEventosDeDiaInteiroApenasDaConta() throws Exception {
        var conta = entrar();
        var outra = entrar();
        criar(outra, DIA);
        criar(outra, HORARIO);
        var reuniao = criar(conta, HORARIO);
        var aniversario = criar(conta, DIA);
        var plantao = criar(conta, """
                {"titulo":"Plantão","inicio":"2027-04-11T23:00:00-03:00","fim":"2027-04-12T01:00:00-03:00"}
                """);
        criar(conta, """
                {"titulo":"Feriado","dataDiaInteiro":"2027-04-13","bloqueiaDia":true}
                """);
        periodo(conta, "2027-04-12", "2027-04-12").andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].id").value(plantao.id().toString()))
                .andExpect(jsonPath("$[1].id").value(aniversario.id().toString()))
                .andExpect(jsonPath("$[2].id").value(reuniao.id().toString()));
        periodo(conta, "2027-04-11", "2027-04-13").andExpect(jsonPath("$.length()").value(4));
        periodo(conta, "2027-04-14", "2027-04-30").andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void respeitaMeiaNoiteNoFusoDaContaInclusiveEmDiaDe23Horas() throws Exception {
        var conta = entrar();
        enviar(conta, put("/api/contas/me/fuso-horario"), """
                {"fusoHorario":"America/New_York"}
                """).andExpect(status().isOk());
        criar(conta, """
                {"titulo":"Antes","inicio":"2026-03-08T04:00:00Z","fim":"2026-03-08T05:00:00Z"}
                """);
        criar(conta, """
                {"titulo":"Dentro","inicio":"2026-03-09T03:30:00Z","fim":"2026-03-09T04:00:00Z"}
                """);
        criar(conta, """
                {"titulo":"Depois","inicio":"2026-03-09T04:00:00Z","fim":"2026-03-09T05:00:00Z"}
                """);
        periodo(conta, "2026-03-08", "2026-03-08").andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].titulo").value("Dentro"));
    }

    @Test
    void rejeitaPeriodoIncompletoInvertidoOuInvalido() throws Exception {
        var conta = entrar();
        mvc.perform(conta.autorizar(get(EVENTOS).param("inicio", "2027-04-12"))).andExpect(status().isBadRequest());
        mvc.perform(conta.autorizar(get(EVENTOS).param("fim", "2027-04-12"))).andExpect(status().isBadRequest());
        periodo(conta, "2027-04-13", "2027-04-12").andExpect(status().isBadRequest());
        periodo(conta, "2027-02-29", "2027-03-01").andExpect(status().isBadRequest());
        periodo(conta, "", "").andExpect(status().isBadRequest());
    }

    @Test
    void criaConsultaEditaEExcluiEvento() throws Exception {
        var conta = entrar();
        var evento = criar(conta, HORARIO);
        var rota = EVENTOS + "/" + evento.id();
        assertEquals(Instant.parse("2027-04-12T12:00:00Z"), evento.inicio());
        assertEquals("America/Sao_Paulo", evento.fusoHorario());
        mvc.perform(conta.autorizar(get(rota))).andExpect(status().isOk())
                .andExpect(jsonPath("$.titulo").value("Reunião"));

        enviar(conta, put(rota), """
                {"titulo":"Férias","descricao":"Viagem","cor":"#36a0BC",
                 "dataDiaInteiro":"2027-04-13","bloqueiaDia":true}
                """).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(evento.id().toString()))
                .andExpect(jsonPath("$.inicio").doesNotExist()).andExpect(jsonPath("$.fim").doesNotExist())
                .andExpect(jsonPath("$.fusoHorario").doesNotExist());
        mvc.perform(conta.autorizar(get(rota))).andExpect(jsonPath("$.titulo").value("Férias"))
                .andExpect(jsonPath("$.descricao").value("Viagem")).andExpect(jsonPath("$.cor").value("#36a0BC"))
                .andExpect(jsonPath("$.dataDiaInteiro").value("2027-04-13"))
                .andExpect(jsonPath("$.bloqueiaDia").value(true));

        mvc.perform(conta.autorizar(delete(rota))).andExpect(status().isNoContent());
        mvc.perform(conta.autorizar(get(rota))).andExpect(status().isNotFound());
        mvc.perform(conta.autorizar(get(EVENTOS))).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void ignoraProprietarioDoCorpoEIsolaContasEmTodasAsOperacoes() throws Exception {
        var a = entrar();
        var b = entrar();
        var pedido = """
                {"titulo":"Privado","contaId":"%s","dataDiaInteiro":"2027-04-12","bloqueiaDia":false}
                """.formatted(b.id());
        var evento = criar(a, pedido);
        var rota = EVENTOS + "/" + evento.id();
        enviar(a, put(rota), pedido).andExpect(status().isOk())
                .andExpect(jsonPath("$.contaId").value(a.id().toString()));
        mvc.perform(b.autorizar(get(EVENTOS))).andExpect(jsonPath("$").isEmpty());
        mvc.perform(b.autorizar(get(rota))).andExpect(status().isNotFound());
        enviar(b, put(rota), HORARIO).andExpect(status().isNotFound());
        mvc.perform(b.autorizar(delete(rota))).andExpect(status().isNotFound());
        mvc.perform(a.autorizar(get(rota))).andExpect(status().isOk())
                .andExpect(jsonPath("$.titulo").value("Privado"));
        assertNotEquals(criar(a, HORARIO).id(), criar(b, HORARIO).id());
        mvc.perform(b.autorizar(get(EVENTOS))).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].contaId").value(b.id().toString()));
    }

    @Test
    void edicaoMantemOFusoDoEventoDepoisDaMudancaDePreferencia() throws Exception {
        var conta = entrar();
        var evento = criar(conta, HORARIO);
        enviar(conta, put("/api/contas/me/fuso-horario"), """
                {"fusoHorario":"Europe/Lisbon"}
                """).andExpect(status().isOk());
        enviar(conta, put(EVENTOS + "/" + evento.id()), HORARIO).andExpect(status().isOk())
                .andExpect(jsonPath("$.fusoHorario").value("America/Sao_Paulo"))
                .andExpect(jsonPath("$.inicio").value("2027-04-12T12:00:00Z"));
        var aniversario = criar(conta, DIA);
        enviar(conta, put(EVENTOS + "/" + aniversario.id()), """
                {"titulo":"Passeio","inicio":"2027-04-13T10:00:00Z","fim":"2027-04-13T11:00:00Z"}
                """).andExpect(status().isOk()).andExpect(jsonPath("$.fusoHorario").value("Europe/Lisbon"))
                .andExpect(jsonPath("$.dataDiaInteiro").doesNotExist());
    }

    @Test
    void rejeitaEventoInvalidoEImpedeSobrescreverReserva() throws Exception {
        var conta = entrar();
        enviar(conta, post(EVENTOS), """
                {"titulo":"Inválido","dataDiaInteiro":"2027-04-12","bloqueiaDia":true,"inicio":"2027-04-12T10:00Z"}
                """).andExpect(status().isBadRequest());
        criar(conta, HORARIO);
        enviar(conta, post(EVENTOS), HORARIO).andExpect(status().isConflict());
        var dia = criar(conta, DIA);
        var rota = EVENTOS + "/" + dia.id();
        enviar(conta, put(rota), HORARIO).andExpect(status().isConflict());
        mvc.perform(conta.autorizar(get(rota))).andExpect(jsonPath("$.titulo").value("Aniversário"));
    }

    @Test
    void edicaoIgnoraOProprioEventoMasRespeitaOProximo() throws Exception {
        var conta = entrar();
        var rota = EVENTOS + "/" + criar(conta, HORARIO).id();
        criar(conta, """
                {"titulo":"Seguinte","inicio":"2027-04-12T10:00:00-03:00","fim":"2027-04-12T11:00:00-03:00"}
                """);
        enviar(conta, put(rota), """
                {"titulo":"Ajustado","inicio":"2027-04-12T12:30:00Z","fim":"2027-04-12T13:00:00Z"}
                """).andExpect(status().isOk());
        var sobreposto = """
                {"titulo":"Sobreposto","inicio":"2027-04-12T12:45:00Z","fim":"2027-04-12T13:15:00Z"}
                """;
        enviar(conta, post(EVENTOS), sobreposto).andExpect(status().isConflict());
        enviar(conta, put(rota), sobreposto).andExpect(status().isConflict());
        mvc.perform(conta.autorizar(get(rota))).andExpect(jsonPath("$.titulo").value("Ajustado"))
                .andExpect(jsonPath("$.fim").value("2027-04-12T13:00:00Z"));
    }

    @Test
    void bloqueioDeDiaInteiroValeNosDoisSentidos() throws Exception {
        var conta = entrar();
        var rota = EVENTOS + "/" + criar(conta, DIA_RESERVADO).id();
        criar(conta, DIA);
        enviar(conta, post(EVENTOS), HORARIO).andExpect(status().isConflict());
        enviar(conta, put(rota), DIA).andExpect(status().isOk());
        criar(conta, HORARIO);
        enviar(conta, put(rota), DIA_RESERVADO).andExpect(status().isConflict());
        mvc.perform(conta.autorizar(get(rota))).andExpect(jsonPath("$.bloqueiaDia").value(false));
    }

    private List<Integer> disputarHorario(Conta conta, MockHttpServletRequestBuilder a,
                                         MockHttpServletRequestBuilder b) throws Exception {
        var largada = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var tarefas = List.of(a, b).stream().map(pedido -> (Callable<Integer>) () -> {
                largada.await(10, TimeUnit.SECONDS);
                return enviar(conta, pedido, HORARIO).andReturn().getResponse().getStatus();
            }).toList();
            var resultados = executor.invokeAll(tarefas, 30, TimeUnit.SECONDS);
            return List.of(resultados.get(0).get(), resultados.get(1).get()).stream().sorted().toList();
        }
    }

    @Test
    void duasCriacoesConcorrentesGeramUmaUnicaReserva() throws Exception {
        var conta = entrar();
        assertEquals(List.of(201, 409), disputarHorario(conta, post(EVENTOS), post(EVENTOS)));
        mvc.perform(conta.autorizar(get(EVENTOS))).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].titulo").value("Reunião"));
    }

    @Test
    void duasEdicoesConcorrentesPreservamOEventoQuePerdeuADisputa() throws Exception {
        var conta = entrar();
        var a = criar(conta, DIA);
        var b = criar(conta, DIA);
        assertEquals(List.of(200, 409), disputarHorario(conta, put(EVENTOS + "/" + a.id()), put(EVENTOS + "/" + b.id())));
        mvc.perform(conta.autorizar(get(EVENTOS))).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.titulo == 'Reunião')]").value(org.hamcrest.Matchers.hasSize(1)))
                .andExpect(jsonPath("$[?(@.titulo == 'Aniversário')]").value(org.hamcrest.Matchers.hasSize(1)));
    }

    private ResultActions problema(ResultActions resposta, int codigo) throws Exception {
        return resposta.andExpect(status().is(codigo))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(codigo))
                .andExpect(jsonPath("$.type").isNotEmpty())
                .andExpect(jsonPath("$.title").isNotEmpty())
                .andExpect(jsonPath("$.detail").isNotEmpty())
                .andExpect(jsonPath("$.instance").isNotEmpty())
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    @Test
    void indicaCamposInvalidosSemExporDadosEnviados() throws Exception {
        var conta = entrar();
        problema(enviar(conta, post(EVENTOS), """
                {"titulo":" ","cor":"segredo","descricao":"privada"}
                """), 400).andExpect(jsonPath("$.erros.titulo").isNotEmpty())
                .andExpect(jsonPath("$.erros.cor").isNotEmpty())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("segredo"))));
        problema(enviar(conta, post(EVENTOS), "{"), 400).andExpect(jsonPath("$.erros.corpo").isNotEmpty());
        problema(enviar(conta, post(EVENTOS), """
                {"titulo":"Teste","dataDiaInteiro":"2027-02-30","bloqueiaDia":true}
                """), 400).andExpect(jsonPath("$.erros.dataDiaInteiro").isNotEmpty());
        problema(enviar(conta, post(EVENTOS), """
                {"titulo":"Teste","dataDiaInteiro":"2027-02-10"}
                """), 400).andExpect(jsonPath("$.erros.bloqueiaDia").isNotEmpty());
        problema(enviar(conta, post(EVENTOS), """
                {"titulo":"Teste","inicio":"2027-04-12T12:00Z","fim":"2027-04-12T13:00Z","fusoHorario":"Invalido"}
                """), 400).andExpect(jsonPath("$.erros.fusoHorario").isNotEmpty());
    }

    @Test
    void rejeitaEdicaoInvalidaEPreservaOriginal() throws Exception {
        var conta = entrar();
        var rota = EVENTOS + "/" + criar(conta, DIA).id();
        problema(enviar(conta, put(rota), """
                {"titulo":"Mudança","inicio":"2027-04-12T12:00:00Z","fim":"2027-04-12T09:00:00-03:00"}
                """), 400).andExpect(jsonPath("$.erros.fim").isNotEmpty());
        mvc.perform(conta.autorizar(get(rota))).andExpect(jsonPath("$.titulo").value("Aniversário"));
    }

    @Test
    void padronizaErrosDeConsultaAcessoEConflito() throws Exception {
        var conta = entrar();
        problema(mvc.perform(get(EVENTOS)), 401);
        problema(mvc.perform(conta.autorizar(get(EVENTOS + "/invalido"))), 400)
                .andExpect(jsonPath("$.erros.id").isNotEmpty());
        problema(periodo(conta, "2027-04-13", "2027-04-12"), 400).andExpect(jsonPath("$.erros.fim").isNotEmpty());
        problema(periodo(conta, "invalido", "2027-04-12"), 400).andExpect(jsonPath("$.erros.inicio").isNotEmpty());
        problema(mvc.perform(conta.autorizar(get(EVENTOS + "/" + UUID.randomUUID()))), 404);
        criar(conta, HORARIO);
        problema(enviar(conta, post(EVENTOS), HORARIO), 409);
        problema(mvc.perform(conta.autorizar(post(EVENTOS).contentType(MediaType.TEXT_PLAIN).content("texto"))), 415);
    }

    @Test
    void exigeAutenticacaoParaTodasAsRotas() throws Exception {
        var rota = EVENTOS + "/" + UUID.randomUUID();
        mvc.perform(get(EVENTOS)).andExpect(status().isUnauthorized());
        mvc.perform(get(rota)).andExpect(status().isUnauthorized());
        mvc.perform(post(EVENTOS).contentType(MediaType.APPLICATION_JSON).content(DIA)).andExpect(status().isUnauthorized());
        mvc.perform(put(rota).contentType(MediaType.APPLICATION_JSON).content(DIA)).andExpect(status().isUnauthorized());
        mvc.perform(delete(rota)).andExpect(status().isUnauthorized());
    }
}
