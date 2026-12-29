package luiz.calendarweater.previsao.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.annotation.PreDestroy;
import luiz.calendarweater.previsao.model.Localizacao;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static luiz.calendarweater.previsao.client.PrevisaoIndisponivelException.Motivo.*;

@Component
public class OpenMeteoClient implements PrevisaoClient {
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm")
            .withZone(ZoneOffset.UTC);
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final ObjectMapper json;
    private final String buscaUrl;
    private final String previsaoUrl;
    private final long tempoLimiteMs;

    public OpenMeteoClient(ObjectMapper json,
            @Value("${previsao.busca-url:https://geocoding-api.open-meteo.com/v1/search}") String buscaUrl,
            @Value("${previsao.previsao-url:https://api.open-meteo.com/v1/forecast}") String previsaoUrl,
            @Value("${previsao.tempo-limite-ms:5000}") long tempoLimiteMs) {
        if (tempoLimiteMs <= 0) {
            throw new IllegalArgumentException("O tempo limite da previsão deve ser positivo.");
        }
        this.tempoLimiteMs = tempoLimiteMs;
        this.json = json;
        this.buscaUrl = buscaUrl;
        this.previsaoUrl = previsaoUrl;
    }

    @PreDestroy
    void encerrar() {
        http.close();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Busca(List<Cidade> results) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Cidade(String name, String admin1, String country, BigDecimal latitude,
                          BigDecimal longitude, String timezone) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Resposta(Horarios hourly, Diaria daily) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Horarios(List<Long> time, List<Integer> precipitation_probability,
                            List<BigDecimal> rain, List<BigDecimal> showers) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Diaria(List<String> time, List<Integer> precipitation_probability_max,
                          List<BigDecimal> rain_sum, List<BigDecimal> showers_sum) {}

    @Override
    public List<Localizacao> buscar(String cidade) {
        var uri = UriComponentsBuilder.fromUriString(buscaUrl).queryParam("name", "{nome}")
                .queryParam("language", "pt").queryParam("count", 5)
                .encode().buildAndExpand(cidade).toUri();
        var locais = consultar(uri, Busca.class).results();
        if (locais == null) {
            return List.of();
        }
        var fusos = ZoneId.getAvailableZoneIds();
        return locais.stream().filter(Objects::nonNull)
                .filter(c -> c.name() != null && c.latitude() != null && c.longitude() != null
                        && c.timezone() != null && fusos.contains(c.timezone()))
                .map(c -> new Localizacao(c.name(), c.admin1(), c.country(), c.latitude(), c.longitude(), c.timezone()))
                .toList();
    }

    private UriComponentsBuilder previsao(Localizacao local) {
        return UriComponentsBuilder.fromUriString(previsaoUrl)
                .queryParam("latitude", local.latitude().toPlainString())
                .queryParam("longitude", local.longitude().toPlainString());
    }

    @Override
    public List<Hora> horas(Localizacao local, Instant primeiroFim, Instant ultimoFim) {
        var uri = previsao(local).queryParam("hourly", "precipitation_probability,rain,showers")
                .queryParam("timeformat", "unixtime")
                .queryParam("start_hour", HORA.format(primeiroFim))
                .queryParam("end_hour", HORA.format(ultimoFim)).build().toUri();
        var dados = consultar(uri, Resposta.class).hourly();
        if (dados == null || dados.time() == null) {
            throw new PrevisaoIndisponivelException(SEM_DADOS);
        }
        var horas = new ArrayList<Hora>();
        for (int i = 0; i < dados.time().size(); i++) {
            var segundo = dados.time().get(i);
            if (segundo != null && segundo >= primeiroFim.getEpochSecond() && segundo <= ultimoFim.getEpochSecond()) {
                horas.add(new Hora(Instant.ofEpochSecond(segundo), valor(dados.precipitation_probability(), i),
                        chuva(dados.rain(), dados.showers(), i)));
            }
        }
        return horas;
    }

    @Override
    public Dia dia(Localizacao local, LocalDate data) {
        var uri = previsao(local).queryParam("daily", "precipitation_probability_max,rain_sum,showers_sum")
                .queryParam("timezone", "{fuso}").queryParam("start_date", data).queryParam("end_date", data)
                .encode().buildAndExpand(local.fusoHorario()).toUri();
        var dados = consultar(uri, Resposta.class).daily();
        if (dados == null || !data.toString().equals(valor(dados.time(), 0))) {
            throw new PrevisaoIndisponivelException(SEM_DADOS);
        }
        return new Dia(valor(dados.precipitation_probability_max(), 0), chuva(dados.rain_sum(), dados.showers_sum(), 0));
    }

    private static <T> T valor(List<T> valores, int indice) {
        return valores == null || indice >= valores.size() ? null : valores.get(indice);
    }

    private static BigDecimal chuva(List<BigDecimal> chuva, List<BigDecimal> pancadas, int indice) {
        var a = valor(chuva, indice);
        var b = valor(pancadas, indice);
        return a == null || b == null ? null : a.add(b);
    }

    private <T> T consultar(URI uri, Class<T> tipo) {
        var requisicao = HttpRequest.newBuilder(uri).GET().build();
        // O limite inclui a leitura do corpo, mesmo se os cabeçalhos já chegaram.
        var chamada = http.sendAsync(requisicao, HttpResponse.BodyHandlers.ofByteArray());
        try {
            var resposta = chamada.get(tempoLimiteMs, TimeUnit.MILLISECONDS);
            if (resposta.statusCode() == 504 || resposta.statusCode() == 408) {
                throw new PrevisaoIndisponivelException(TEMPO_ESGOTADO);
            }
            if (resposta.statusCode() != 200) {
                throw new PrevisaoIndisponivelException(PROVEDOR_INDISPONIVEL);
            }
            T dados = json.readValue(resposta.body(), tipo);
            if (dados == null) {
                throw new PrevisaoIndisponivelException(RESPOSTA_INVALIDA);
            }
            return dados;
        } catch (TimeoutException ex) {
            chamada.cancel(true);
            throw new PrevisaoIndisponivelException(TEMPO_ESGOTADO);
        } catch (InterruptedException ex) {
            chamada.cancel(true);
            Thread.currentThread().interrupt();
            throw new PrevisaoIndisponivelException(PROVEDOR_INDISPONIVEL);
        } catch (ExecutionException ex) {
            throw new PrevisaoIndisponivelException(ex.getCause() instanceof HttpTimeoutException
                    ? TEMPO_ESGOTADO : PROVEDOR_INDISPONIVEL);
        } catch (JacksonException ex) {
            throw new PrevisaoIndisponivelException(RESPOSTA_INVALIDA);
        }
    }
}
