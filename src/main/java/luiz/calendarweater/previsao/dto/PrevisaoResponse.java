package luiz.calendarweater.previsao.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record PrevisaoResponse(String fusoHorario, LocalDate dataDiaInteiro, Integer probabilidadeMaximaPercentual,
                               BigDecimal chuvaDiaMm, Faixa pico, List<Faixa> horas, String fonte) {
    public record Faixa(String inicio, String fim, Integer probabilidadePercentual, BigDecimal chuvaMm) {}
}
