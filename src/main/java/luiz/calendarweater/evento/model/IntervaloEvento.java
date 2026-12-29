package luiz.calendarweater.evento.model;

import java.time.ZoneId;
import java.time.ZonedDateTime;

/** Intervalo com início inclusivo e fim exclusivo, comparado por instante. */
public record IntervaloEvento(ZonedDateTime inicio, ZonedDateTime fim) {

    public IntervaloEvento {
        if (inicio == null || fim == null) {
            throw new IllegalArgumentException("O início e o fim são obrigatórios.");
        }
        if (!fim.isAfter(inicio)) {
            throw new CampoEventoInvalidoException("fim", "O fim deve ser posterior ao início.");
        }
    }

    public boolean conflitaCom(IntervaloEvento outro) {
        return inicio.isBefore(outro.fim) && fim.isAfter(outro.inicio);
    }

    public boolean conflitaCom(DiaInteiro dia, ZoneId fusoConta) {
        return dia.conflitaCom(this, fusoConta);
    }
}
