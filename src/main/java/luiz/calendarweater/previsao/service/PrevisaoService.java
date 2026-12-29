package luiz.calendarweater.previsao.service;

import luiz.calendarweater.evento.service.EventoService;
import luiz.calendarweater.previsao.client.PrevisaoClient;
import luiz.calendarweater.previsao.client.PrevisaoIndisponivelException;
import luiz.calendarweater.previsao.dto.PrevisaoResponse;
import luiz.calendarweater.previsao.dto.PrevisaoResponse.Faixa;
import luiz.calendarweater.previsao.model.Localizacao;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static luiz.calendarweater.previsao.client.PrevisaoIndisponivelException.Motivo.*;

@Service
public class PrevisaoService {
    private static final String FONTE = "https://open-meteo.com/";
    private final EventoService eventos;
    private final PrevisaoClient cliente;

    public PrevisaoService(EventoService eventos, PrevisaoClient cliente) {
        this.eventos = eventos;
        this.cliente = cliente;
    }

    public List<Localizacao> buscar(String cidade) {
        return cliente.buscar(cidade.strip());
    }

    public PrevisaoResponse consultar(UUID contaId, UUID eventoId) {
        var evento = eventos.consultar(contaId, eventoId);
        var local = evento.localizacao();
        if (local == null) {
            throw new PrevisaoIndisponivelException(SEM_LOCALIZACAO);
        }
        var fuso = ZoneId.of(local.fusoHorario());
        var hoje = LocalDate.now(fuso);
        if (evento.dataDiaInteiro() != null) {
            var data = evento.dataDiaInteiro();
            verificarAlcance(hoje, data, data);
            var dia = cliente.dia(local, data);
            if (dia.probabilidadeMaxima() == null && dia.chuvaMm() == null) {
                throw new PrevisaoIndisponivelException(SEM_DADOS);
            }
            return new PrevisaoResponse(fuso.getId(), data, dia.probabilidadeMaxima(), dia.chuvaMm(),
                    null, List.of(), FONTE);
        }
        var inicio = evento.inicio();
        var fimInclusivo = evento.fim().minusNanos(1);
        verificarAlcance(hoje, inicio.atZone(fuso).toLocalDate(), fimInclusivo.atZone(fuso).toLocalDate());
        // Cada marca da Open-Meteo representa o fim da hora medida.
        var primeiroFim = inicio.truncatedTo(ChronoUnit.HOURS).plus(1, ChronoUnit.HOURS);
        var ultimoFim = fimInclusivo.truncatedTo(ChronoUnit.HOURS).plus(1, ChronoUnit.HOURS);
        return resumir(fuso, primeiroFim, ultimoFim, cliente.horas(local, primeiroFim, ultimoFim));
    }

    private void verificarAlcance(LocalDate hoje, LocalDate inicio, LocalDate fim) {
        if (inicio.isBefore(hoje) || fim.isAfter(hoje.plusDays(15))) {
            throw new PrevisaoIndisponivelException(FORA_DO_ALCANCE);
        }
    }

    private PrevisaoResponse resumir(ZoneId fuso, Instant primeiroFim, Instant ultimoFim,
                                     List<PrevisaoClient.Hora> horas) {
        var formato = DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(fuso);
        var faixas = new ArrayList<Faixa>();
        Faixa pico = null;
        boolean completo = true;
        var esperado = primeiroFim;
        for (var hora : horas) {
            if (!esperado.equals(hora.fim())) {
                throw new PrevisaoIndisponivelException(SEM_DADOS);
            }
            var faixa = new Faixa(formato.format(hora.fim().minus(1, ChronoUnit.HOURS)),
                    formato.format(hora.fim()), hora.probabilidade(), hora.chuvaMm());
            faixas.add(faixa);
            if (hora.probabilidade() == null) {
                completo = false;
            } else if (pico == null || hora.probabilidade() > pico.probabilidadePercentual()) {
                pico = faixa;
            }
            esperado = esperado.plus(1, ChronoUnit.HOURS);
        }
        if (!esperado.equals(ultimoFim.plus(1, ChronoUnit.HOURS))
                || faixas.stream().allMatch(f -> f.probabilidadePercentual() == null && f.chuvaMm() == null)) {
            throw new PrevisaoIndisponivelException(SEM_DADOS);
        }
        if (!completo) {
            pico = null;
        }
        return new PrevisaoResponse(fuso.getId(), null, pico == null ? null : pico.probabilidadePercentual(),
                null, pico, faixas, FONTE);
    }
}
