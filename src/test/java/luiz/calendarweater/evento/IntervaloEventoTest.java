package luiz.calendarweater.evento;

import luiz.calendarweater.evento.model.IntervaloEvento;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class IntervaloEventoTest {

    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");

    @ParameterizedTest(name = "{0} até {1} é inválido")
    @CsvSource(textBlock = """
            ,                       2026-12-28T10:00-03:00
            2026-12-28T09:00-03:00,
            2026-12-28T09:00-03:00, 2026-12-28T09:00-03:00
            2026-12-28T10:00-03:00, 2026-12-28T09:00-03:00
            2026-12-28T09:00-03:00, 2026-12-28T12:00Z
            2026-12-28T09:00-03:00, 2026-12-28T11:30Z
            """)
    void rejeitaIntervaloInvalido(ZonedDateTime inicio, ZonedDateTime fim) {
        assertThrows(IllegalArgumentException.class, () -> new IntervaloEvento(inicio, fim));
    }

    @ParameterizedTest(name = "{0} até {1} conflita com 9h–10h em São Paulo? {2}")
    @CsvSource(textBlock = """
            2026-12-28T07:00-03:00, 2026-12-28T08:00-03:00, false
            2026-12-28T08:00-03:00, 2026-12-28T09:00-03:00, false
            2026-12-28T08:30-03:00, 2026-12-28T09:30-03:00, true
            2026-12-28T09:00-03:00, 2026-12-28T10:00-03:00, true
            2026-12-28T09:15-03:00, 2026-12-28T09:45-03:00, true
            2026-12-28T08:00-03:00, 2026-12-28T11:00-03:00, true
            2026-12-28T09:30-03:00, 2026-12-28T10:30-03:00, true
            2026-12-28T10:00-03:00, 2026-12-28T11:00-03:00, false
            2026-12-29T09:00-03:00, 2026-12-29T10:00-03:00, false
            2026-12-28T09:00Z,      2026-12-28T10:00Z,      false
            2026-12-28T12:00Z,      2026-12-28T13:00Z,      true
            2026-12-28T12:30Z,      2026-12-28T13:30Z,      true
            2026-12-28T13:00Z,      2026-12-28T14:00Z,      false
            """)
    void verificaConflitoPorInstante(ZonedDateTime inicio, ZonedDateTime fim, boolean esperado) {
        var noveHoras = ZonedDateTime.of(2026, 12, 28, 9, 0, 0, 0, SAO_PAULO);
        var existente = new IntervaloEvento(noveHoras, noveHoras.plusHours(1));
        var novo = new IntervaloEvento(inicio, fim);

        assertEquals(esperado, novo.conflitaCom(existente));
        assertEquals(esperado, existente.conflitaCom(novo));
    }

    @ParameterizedTest(name = "{0} até {1} conflita com 23h30–0h30? {2}")
    @CsvSource(textBlock = """
            2026-12-28T23:00-03:00, 2026-12-28T23:30-03:00, false
            2026-12-28T23:45-03:00, 2026-12-29T00:15-03:00, true
            2026-12-29T00:00-03:00, 2026-12-29T01:00-03:00, true
            2026-12-29T00:30-03:00, 2026-12-29T01:00-03:00, false
            """)
    void verificaConflitoNaViradaDoDia(ZonedDateTime inicio, ZonedDateTime fim, boolean esperado) {
        var noite = ZonedDateTime.of(2026, 12, 28, 23, 30, 0, 0, SAO_PAULO);
        var existente = new IntervaloEvento(noite, noite.plusHours(1));
        var novo = new IntervaloEvento(inicio, fim);

        assertEquals(esperado, novo.conflitaCom(existente));
    }
}
