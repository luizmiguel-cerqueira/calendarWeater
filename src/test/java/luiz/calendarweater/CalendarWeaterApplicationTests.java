package luiz.calendarweater;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CalendarWeaterApplicationTests extends IntegracaoPostgres {

    @Autowired
    JdbcTemplate banco;

    @Test
    void disponibilizaInterfaceSemExporAgenda(@Autowired MockMvc mvc) throws Exception {
        for (String rota : new String[]{"/", "/index.html", "/agenda.css", "/agenda.js", "/serra.svg"}) {
            mvc.perform(get(rota)).andExpect(status().isOk());
        }
        mvc.perform(get("/api/eventos")).andExpect(status().isUnauthorized());
    }

    private UUID conta() {
        return banco.queryForObject("""
                INSERT INTO calendario.conta(nome, email, senha_hash)
                VALUES ('Teste', ?, 'teste') RETURNING id
                """, UUID.class, UUID.randomUUID() + "@example.org");
    }

    private UUID reservar(UUID conta) {
        return banco.queryForObject("""
                INSERT INTO calendario.evento(conta_id, titulo, inicio, fim, fuso_horario)
                VALUES (?, 'Teste', '2026-12-29 01:00Z', '2026-12-29 02:00Z', 'UTC') RETURNING id
                """, UUID.class, conta);
    }

    @Test
    void compartilhaSomenteComDestinatarioAteRevogacao() {
        var evento = reservar(conta());
        var destinatario = conta();
        var terceiro = conta();
        String consulta = """
                SELECT count(*) FROM calendario.evento_permissao
                WHERE evento_id = ? AND conta_destinataria_id = ?
                AND NOT (pode_editar OR pode_excluir OR pode_compartilhar)
                """;
        banco.update("INSERT INTO calendario.evento_permissao(evento_id, conta_destinataria_id) VALUES (?, ?)",
                evento, destinatario);
        assertEquals(1, banco.queryForObject(consulta, Integer.class, evento, destinatario));
        assertEquals(0, banco.queryForObject(consulta, Integer.class, evento, terceiro));
        banco.update("DELETE FROM calendario.evento_permissao WHERE evento_id = ? AND conta_destinataria_id = ?",
                evento, destinatario);
        assertEquals(0, banco.queryForObject(consulta, Integer.class, evento, destinatario));
    }

    @Test
    void recalculaBloqueioAoMudarFusoEImpedeConflito() {
        var conta = conta();
        String dia = """
                INSERT INTO calendario.evento(conta_id, titulo, data_dia_inteiro, bloqueia_dia)
                VALUES (?, 'Dia inteiro', '2026-12-28', ?)
                """;
        banco.update(dia, conta, false);
        banco.update(dia, conta, true);
        assertThrows(DataIntegrityViolationException.class, () -> reservar(conta));
        banco.update("UPDATE calendario.conta SET fuso_horario='UTC' WHERE id=?", conta);
        reservar(conta);
        assertThrows(DataIntegrityViolationException.class, () ->
                banco.update("UPDATE calendario.conta SET fuso_horario='America/Sao_Paulo' WHERE id=?", conta));
    }

    @Test
    void apenasUmaReservaSimultaneaPersiste() throws Exception {
        var conta = conta();
        var largada = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Integer> tentativa = () -> {
                largada.await();
                try {
                    reservar(conta);
                    return 1;
                } catch (DataIntegrityViolationException erro) {
                    assertEquals("23P01", ((SQLException) erro.getMostSpecificCause()).getSQLState());
                    return 0;
                }
            };
            var primeira = executor.submit(tentativa);
            var segunda = executor.submit(tentativa);
            largada.countDown();
            assertEquals(1, primeira.get() + segunda.get());
        }
        assertEquals(1, banco.queryForObject("SELECT count(*) FROM calendario.evento WHERE conta_id=?",
                Integer.class, conta));
    }

}
