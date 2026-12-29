package luiz.calendarweater.evento;

import luiz.calendarweater.evento.model.DiaInteiro;
import luiz.calendarweater.evento.model.IntervaloEvento;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiaInteiroTest {

    private static final LocalDate DATA = LocalDate.of(2026, 12, 28);
    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");

    @Test
    void rejeitaDataAusente() {
        assertThrows(IllegalArgumentException.class, () -> new DiaInteiro(null, false));
    }

    @ParameterizedTest
    @CsvSource(textBlock = """
            true,  true,  2026-12-28, true
            true,  false, 2026-12-28, false
            false, false, 2026-12-28, false
            true,  true,  2026-12-29, false
            """)
    void exigeDoisBloqueiosNaMesmaData(boolean bloqueia, boolean outroBloqueia, LocalDate outraData,
                                       boolean esperado) {
        var dia = new DiaInteiro(DATA, bloqueia);
        var outro = new DiaInteiro(outraData, outroBloqueia);

        assertEquals(esperado, dia.conflitaCom(outro));
        assertEquals(esperado, outro.conflitaCom(dia));
    }

    @ParameterizedTest
    @CsvSource(textBlock = """
            false, 2026-12-28T09:00-03:00, 2026-12-28T10:00-03:00, false
            true,  2026-12-28T09:00-03:00, 2026-12-28T10:00-03:00, true
            true,  2026-12-27T23:00-03:00, 2026-12-28T00:00-03:00, false
            true,  2026-12-27T23:00-03:00, 2026-12-28T00:01-03:00, true
            true,  2026-12-28T23:59-03:00, 2026-12-29T01:00-03:00, true
            true,  2026-12-29T00:00-03:00, 2026-12-29T01:00-03:00, false
            """)
    void verificaBloqueioDoHorario(boolean bloqueia, ZonedDateTime inicio, ZonedDateTime fim, boolean esperado) {
        var dia = new DiaInteiro(DATA, bloqueia);
        var horario = new IntervaloEvento(inicio, fim);

        assertEquals(esperado, dia.conflitaCom(horario, SAO_PAULO));
        assertEquals(esperado, horario.conflitaCom(dia, SAO_PAULO));
    }

    @Test
    void usaFusoDaContaSemMudarADataDoEvento() {
        var dia = new DiaInteiro(DATA, true);
        var inicio = ZonedDateTime.parse("2026-12-29T01:00Z");
        var horario = new IntervaloEvento(inicio, inicio.plusHours(1));

        assertTrue(dia.conflitaCom(horario, SAO_PAULO));
        assertFalse(dia.conflitaCom(horario, ZoneId.of("UTC")));
        assertEquals(DATA, dia.data());
    }

    @ParameterizedTest
    @CsvSource(textBlock = """
            2026-12-28, America/Sao_Paulo, 24
            2026-03-08, America/New_York,  23
            2026-11-01, America/New_York,  25
            """)
    void respeitaAQuantidadeDeHorasDoDia(LocalDate data, ZoneId fuso, int horas) {
        var intervalo = new DiaInteiro(data, true).intervaloNoFuso(fuso);

        assertEquals(Duration.ofHours(horas), Duration.between(intervalo.inicio(), intervalo.fim()));
        assertEquals(data, intervalo.inicio().toLocalDate());
        assertEquals(data.plusDays(1), intervalo.fim().toLocalDate());
    }
}
