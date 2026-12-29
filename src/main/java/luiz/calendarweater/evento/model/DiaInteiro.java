package luiz.calendarweater.evento.model;

import java.time.LocalDate;
import java.time.ZoneId;

/** Data de calendário que se mantém ao alterar o fuso da conta. */
public record DiaInteiro(LocalDate data, boolean bloqueiaDia) {

    public DiaInteiro {
        if (data == null) {
            throw new IllegalArgumentException("A data do evento de dia inteiro é obrigatória.");
        }
    }

    public IntervaloEvento intervaloNoFuso(ZoneId fusoConta) {
        return new IntervaloEvento(data.atStartOfDay(fusoConta), data.plusDays(1).atStartOfDay(fusoConta));
    }

    public boolean conflitaCom(DiaInteiro outro) {
        return bloqueiaDia && outro.bloqueiaDia && data.equals(outro.data);
    }

    public boolean conflitaCom(IntervaloEvento horario, ZoneId fusoConta) {
        return bloqueiaDia && intervaloNoFuso(fusoConta).conflitaCom(horario);
    }
}
