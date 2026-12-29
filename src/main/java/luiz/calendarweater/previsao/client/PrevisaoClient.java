package luiz.calendarweater.previsao.client;

import luiz.calendarweater.previsao.model.Localizacao;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public interface PrevisaoClient {
    record Hora(Instant fim, Integer probabilidade, BigDecimal chuvaMm) {}
    record Dia(Integer probabilidadeMaxima, BigDecimal chuvaMm) {}

    List<Localizacao> buscar(String cidade);
    List<Hora> horas(Localizacao local, Instant primeiroFim, Instant ultimoFim);
    Dia dia(Localizacao local, LocalDate data);
}
