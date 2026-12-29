package luiz.calendarweater.evento;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PrevisaoApiTest extends EventoIntegracao {
    private static final LocalDate DATA = LocalDate.now(ZoneId.of("America/Sao_Paulo")).plusDays(2);
    private static final String LOCAL = """
            {"cidade":"São Paulo","estado":"São Paulo","pais":"Brasil","latitude":-23.55,
             "longitude":-46.63,"fusoHorario":"America/Sao_Paulo"}
            """;
    private static HttpServer servidor;
    private static final List<String> consultas = new CopyOnWriteArrayList<>();
    private static volatile String resposta;
    private static volatile int statusProvedor;
    private static volatile CountDownLatch liberarCorpo;

    @DynamicPropertySource
    static void simular(DynamicPropertyRegistry registro) throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", troca -> {
            try (troca) {
                consultas.add(troca.getRequestMethod() + " " + troca.getRequestURI().getPath()
                        + "?" + troca.getRequestURI().getQuery());
                if (troca.getRequestHeaders().containsKey("Authorization")
                        || troca.getRequestHeaders().containsKey("Cookie") || troca.getRequestBody().read() != -1) {
                    troca.sendResponseHeaders(400, -1);
                    return;
                }
                byte[] corpo = resposta.getBytes(StandardCharsets.UTF_8);
                troca.getResponseHeaders().set("Content-Type", "application/json");
                var espera = liberarCorpo;
                troca.sendResponseHeaders(statusProvedor, corpo.length);
                if (espera != null) {
                    troca.getResponseBody().flush();
                    try {
                        espera.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                    return;
                }
                troca.getResponseBody().write(corpo);
            }
        });
        servidor.start();
        var base = "http://127.0.0.1:" + servidor.getAddress().getPort();
        registro.add("previsao.busca-url", () -> base + "/search");
        registro.add("previsao.previsao-url", () -> base + "/forecast");
        registro.add("previsao.tempo-limite-ms", () -> 1000);
    }

    @AfterAll
    static void parar() {
        if (servidor != null) servidor.stop(0);
    }

    @BeforeEach
    void limpar() {
        consultas.clear();
        statusProvedor = 200;
        liberarCorpo = null;
        resposta = "{}";
    }

    private String passeio(Conta dono, LocalDate data) throws Exception {
        var evento = criar(dono, """
                {"titulo":"Passeio","dataDiaInteiro":"%s","bloqueiaDia":false,"localizacao":%s}
                """.formatted(data, LOCAL));
        return EVENTOS + "/" + evento.id();
    }

    private void verificarFalha(Conta dono, String rota, int codigo, String motivo) throws Exception {
        mvc.perform(dono.autorizar(get(rota + "/previsao")))
                .andExpect(status().is(codigo))
                .andExpect(jsonPath("$.motivo").value(motivo))
                .andExpect(jsonPath("$.detail").isNotEmpty());
        mvc.perform(dono.autorizar(get(rota))).andExpect(status().isOk())
                .andExpect(jsonPath("$.titulo").value("Passeio"));
    }

    @Test
    void semLocalizacaoNaoChamaProvedor() throws Exception {
        var dono = entrar();
        var evento = criar(dono, """
                {"titulo":"Passeio","dataDiaInteiro":"%s","bloqueiaDia":false}
                """.formatted(DATA));
        verificarFalha(dono, EVENTOS + "/" + evento.id(), 422, "SEM_LOCALIZACAO");
        assertTrue(consultas.isEmpty());
    }

    @Test
    void dispensaConsultaForaDoAlcanceEIncluiUltimoDiaValido() throws Exception {
        var dono = entrar();
        var hoje = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
        verificarFalha(dono, passeio(dono, hoje.minusDays(1)), 422, "FORA_DO_ALCANCE");
        verificarFalha(dono, passeio(dono, hoje.plusDays(16)), 422, "FORA_DO_ALCANCE");
        assertTrue(consultas.isEmpty());
        var ultimo = hoje.plusDays(15);
        resposta = """
                {"daily":{"time":["%s"],"precipitation_probability_max":[0],"rain_sum":[0],"showers_sum":[0]}}
                """.formatted(ultimo);
        mvc.perform(dono.autorizar(get(passeio(dono, ultimo) + "/previsao")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.chuvaDiaMm").value(0));
        assertEquals(1, consultas.size());
    }

    @Test
    void limitaEsperaMesmoQuandoCorpoNaoTerminaEPermiteNovaConsulta() throws Exception {
        var dono = entrar();
        liberarCorpo = new CountDownLatch(1);
        String rota;
        try {
            rota = passeio(dono, DATA);
            verificarFalha(dono, rota, 504, "TEMPO_ESGOTADO");
            assertEquals(1, consultas.size());
        } finally {
            liberarCorpo.countDown();
            liberarCorpo = null;
        }
        resposta = """
                {"daily":{"time":["%s"],"precipitation_probability_max":[85]}}
                """.formatted(DATA);
        mvc.perform(dono.autorizar(get(rota + "/previsao"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.probabilidadeMaximaPercentual").value(85))
                .andExpect(jsonPath("$.chuvaDiaMm").doesNotExist());
    }

    @ParameterizedTest
    @ValueSource(ints = {429, 503})
    void falhaExternaNaoImpedeCadastroConsultaOuEdicao(int codigo) throws Exception {
        var dono = entrar();
        statusProvedor = codigo;
        mvc.perform(dono.autorizar(get("/api/localizacoes").param("cidade", "São Paulo")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.motivo").value("PROVEDOR_INDISPONIVEL"));
        var rota = passeio(dono, DATA);
        verificarFalha(dono, rota, 503, "PROVEDOR_INDISPONIVEL");
        enviar(dono, put(rota), """
                {"titulo":"Passeio alterado","dataDiaInteiro":"%s","bloqueiaDia":false,"localizacao":%s}
                """.formatted(DATA, LOCAL)).andExpect(status().isOk());
        mvc.perform(dono.autorizar(get(rota))).andExpect(jsonPath("$.titulo").value("Passeio alterado"));
        assertEquals(2, consultas.size());
    }

    @Test
    void diferenciaRespostaInvalidaDeAusenciaDeMedicoes() throws Exception {
        var dono = entrar();
        var rota = passeio(dono, DATA);
        resposta = "não é JSON";
        verificarFalha(dono, rota, 502, "RESPOSTA_INVALIDA");
        resposta = """
                {"daily":{"time":["%s"],"precipitation_probability_max":[null]}}
                """.formatted(DATA);
        verificarFalha(dono, rota, 503, "SEM_DADOS");
        var evento = criar(dono, """
                {"titulo":"Passeio","inicio":"%sT09:00:00-03:00","fim":"%sT10:00:00-03:00","localizacao":%s}
                """.formatted(DATA, DATA, LOCAL));
        resposta = """
                {"hourly":{"time":[%d],"precipitation_probability":[null],"rain":[null],"showers":[null]}}
                """.formatted(DATA.atTime(13, 0).toEpochSecond(ZoneOffset.UTC));
        verificarFalha(dono, EVENTOS + "/" + evento.id(), 503, "SEM_DADOS");
    }

    @Test
    void selecionaCidadeEConsultaSomenteHorasSobrepostas() throws Exception {
        var dono = entrar();
        resposta = """
                {"results":[{"name":"São Paulo","admin1":"São Paulo","country":"Brasil","id":1,
                "latitude":-23.55,"longitude":-46.63,"timezone":"America/Sao_Paulo"}]}
                """;
        var busca = mvc.perform(dono.autorizar(get("/api/localizacoes").param("cidade", "São Paulo")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cidades[0].cidade").value("São Paulo"))
                .andReturn().getResponse();
        var local = json.readTree(busca.getContentAsByteArray()).get("cidades").get(0);
        var evento = criar(dono, """
                {"titulo":"Reunião privada","descricao":"Confidencial","inicio":"%sT09:15:00-03:00",
                 "fim":"%sT11:00:00-03:00","localizacao":%s}
                """.formatted(DATA, DATA, local));
        assertEquals("São Paulo", evento.localizacao().cidade());
        assertEquals(List.of("GET /search?name=São Paulo&language=pt&count=5"), consultas);

        var primeiro = DATA.atTime(13, 0).toEpochSecond(ZoneOffset.UTC);
        resposta = """
                {"hourly":{"time":[%d,%d],"precipitation_probability":[20,78],
                "rain":[0.0,1.2],"showers":[0.0,0.3]}}
                """.formatted(primeiro, primeiro + 3600);
        var rota = EVENTOS + "/" + evento.id() + "/previsao";
        mvc.perform(dono.autorizar(get(rota))).andExpect(status().isOk())
                .andExpect(jsonPath("$.probabilidadeMaximaPercentual").value(78))
                .andExpect(jsonPath("$.horas.length()").value(2))
                .andExpect(jsonPath("$.horas[0].inicio").value(DATA + "T09:00:00-03:00"))
                .andExpect(jsonPath("$.pico.inicio").value(DATA + "T10:00:00-03:00"))
                .andExpect(jsonPath("$.pico.fim").value(DATA + "T11:00:00-03:00"))
                .andExpect(jsonPath("$.pico.chuvaMm").value(1.5));
        assertEquals("GET /forecast?latitude=-23.550000&longitude=-46.630000"
                + "&hourly=precipitation_probability,rain,showers&timeformat=unixtime"
                + "&start_hour=" + DATA + "T13:00&end_hour=" + DATA + "T14:00", consultas.getLast());
    }

    @Test
    void usaDataDaCidadeEPermissaoAtualDoEvento() throws Exception {
        var dono = entrar();
        var leitor = entrar();
        var evento = criar(dono, """
                {"titulo":"Passeio","dataDiaInteiro":"%s","bloqueiaDia":false}
                """.formatted(DATA));
        var rota = EVENTOS + "/" + evento.id();
        enviar(dono, put(rota), """
                {"titulo":"Passeio","dataDiaInteiro":"%s","bloqueiaDia":false,"localizacao":%s}
                """.formatted(DATA, LOCAL)).andExpect(status().isOk());
        var previsao = rota + "/previsao";
        var permissao = rota + "/permissoes/" + leitor.id();
        mvc.perform(get(previsao)).andExpect(status().isUnauthorized());
        mvc.perform(leitor.autorizar(get(previsao))).andExpect(status().isNotFound());
        assertTrue(consultas.isEmpty());
        mvc.perform(dono.autorizar(put(permissao))).andExpect(status().isNoContent());
        resposta = """
                {"daily":{"time":["%s"],"precipitation_probability_max":[65],"rain_sum":[2.3],"showers_sum":[1.1]}}
                """.formatted(DATA);
        mvc.perform(leitor.autorizar(get(previsao))).andExpect(status().isOk())
                .andExpect(jsonPath("$.dataDiaInteiro").value(DATA.toString()))
                .andExpect(jsonPath("$.probabilidadeMaximaPercentual").value(65))
                .andExpect(jsonPath("$.chuvaDiaMm").value(3.4));
        mvc.perform(dono.autorizar(delete(permissao))).andExpect(status().isNoContent());
        mvc.perform(leitor.autorizar(get(previsao))).andExpect(status().isNotFound());
        assertEquals(List.of("GET /forecast?latitude=-23.550000&longitude=-46.630000"
                + "&daily=precipitation_probability_max,rain_sum,showers_sum"
                + "&timezone=America/Sao_Paulo&start_date=" + DATA + "&end_date=" + DATA), consultas);
        mvc.perform(dono.autorizar(delete(rota))).andExpect(status().isNoContent());
    }

    @Test
    void incluiAHoraFinalParcialNaViradaDoDiaSemInventarVolume() throws Exception {
        var dono = entrar();
        var evento = criar(dono, """
                {"titulo":"Viagem","inicio":"%sT23:45:00-03:00","fim":"%sT00:05:00-03:00","localizacao":%s}
                """.formatted(DATA, DATA.plusDays(1), LOCAL));
        var meiaNoite = DATA.plusDays(1).atTime(3, 0).toEpochSecond(ZoneOffset.UTC);
        resposta = """
                {"hourly":{"time":[%d,%d],"precipitation_probability":[45,70],
                "rain":[0.2,null],"showers":[0.0,0.1]}}
                """.formatted(meiaNoite, meiaNoite + 3600);
        mvc.perform(dono.autorizar(get(EVENTOS + "/" + evento.id() + "/previsao")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.horas.length()").value(2))
                .andExpect(jsonPath("$.pico.inicio").value(DATA.plusDays(1) + "T00:00:00-03:00"))
                .andExpect(jsonPath("$.pico.chuvaMm").doesNotExist());
    }

    @Test
    void validaCoordenadasAntesDeSalvar() throws Exception {
        var dono = entrar();
        enviar(dono, post(EVENTOS), """
                {"titulo":"Passeio","dataDiaInteiro":"%s","bloqueiaDia":true,"localizacao":%s}
                """.formatted(DATA, LOCAL.replace("-23.55", "120")))
                .andExpect(status().isBadRequest());
        assertTrue(consultas.isEmpty());
    }
}
