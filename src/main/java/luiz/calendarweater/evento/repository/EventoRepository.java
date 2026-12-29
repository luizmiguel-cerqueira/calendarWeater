package luiz.calendarweater.evento.repository;

import luiz.calendarweater.evento.dto.EventoResponse;
import luiz.calendarweater.evento.model.DadosEvento;
import luiz.calendarweater.previsao.model.Localizacao;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class EventoRepository {
    private static final String CONSULTA = """
            SELECT e.id, e.conta_id, e.conta_id <> :conta AS compartilhado_comigo,
                   (e.conta_id = :conta AND e.reserva IS NOT NULL) AS ocupa_horario,
                   e.titulo, e.descricao, e.inicio, e.fim, e.fuso_horario,
                   e.data_dia_inteiro, e.bloqueia_dia, e.cor, e.criado_em, e.atualizado_em,
                   e.localizacao_id, l.cidade, l.estado, l.pais, l.latitude, l.longitude, l.fuso_horario AS fuso_local
            FROM calendario.evento e LEFT JOIN calendario.localizacao l ON l.id = e.localizacao_id
            """;
    private static final String VISIVEIS = CONSULTA + """
            WHERE (e.conta_id = :conta OR EXISTS (
                SELECT 1 FROM calendario.evento_permissao p
                WHERE p.evento_id = e.id AND p.conta_destinataria_id = :conta
            ))
            """;

    private static final RowMapper<EventoResponse> EVENTO = (rs, linha) -> {
        var localId = rs.getObject("localizacao_id", UUID.class);
        var local = localId == null ? null : new Localizacao(rs.getString("cidade"), rs.getString("estado"),
                rs.getString("pais"), rs.getBigDecimal("latitude"), rs.getBigDecimal("longitude"),
                rs.getString("fuso_local"));
        var inicio = rs.getObject("inicio", OffsetDateTime.class);
        var fim = rs.getObject("fim", OffsetDateTime.class);
        return new EventoResponse(rs.getObject("id", UUID.class), rs.getObject("conta_id", UUID.class),
                rs.getBoolean("compartilhado_comigo"), rs.getBoolean("ocupa_horario"),
                rs.getString("titulo"), rs.getString("descricao"),
                inicio == null ? null : inicio.toInstant(), fim == null ? null : fim.toInstant(),
                rs.getString("fuso_horario"), rs.getObject("data_dia_inteiro", LocalDate.class),
                rs.getObject("bloqueia_dia", Boolean.class), rs.getString("cor"), localId, local,
                rs.getTimestamp("criado_em").toInstant(), rs.getTimestamp("atualizado_em").toInstant());
    };

    private final JdbcClient banco;

    public EventoRepository(JdbcClient banco) {
        this.banco = banco;
    }

    public EventoResponse criar(UUID contaId, DadosEvento dados) {
        var comando = banco.sql("""
                INSERT INTO calendario.evento
                    (conta_id, titulo, descricao, inicio, fim, fuso_horario, data_dia_inteiro, bloqueia_dia, cor, localizacao_id)
                VALUES
                    (:conta, :titulo, :descricao, :inicio, :fim, :fuso, :data, :bloqueia, :cor, :local)
                RETURNING id
                """).param("conta", contaId);
        UUID id = preencher(comando, dados).query(UUID.class).single();
        return consultar(contaId, id).orElseThrow();
    }

    public List<EventoResponse> listar(UUID contaId) {
        return banco.sql(VISIVEIS + " ORDER BY criado_em DESC, id")
                .param("conta", contaId).query(EVENTO).list();
    }

    public List<EventoResponse> listarPorPeriodo(UUID contaId, LocalDate inicio, LocalDate fim, ZoneId fuso) {
        // O último dia entra por inteiro, mesmo quando a mudança de fuso altera a duração do dia.
        return banco.sql(VISIVEIS + """
                AND (
                    (inicio < :limite AND fim > :primeiroInstante)
                    OR data_dia_inteiro BETWEEN :primeiroDia AND :ultimoDia
                )
                ORDER BY COALESCE(inicio, CAST(data_dia_inteiro AS timestamp) AT TIME ZONE :fuso),
                         inicio NULLS FIRST, id
                """).param("conta", contaId)
                .param("primeiroInstante", inicio.atStartOfDay(fuso).toOffsetDateTime())
                .param("limite", fim.plusDays(1).atStartOfDay(fuso).toOffsetDateTime())
                .param("primeiroDia", inicio).param("ultimoDia", fim).param("fuso", fuso.getId())
                .query(EVENTO).list();
    }

    public Optional<EventoResponse> consultar(UUID contaId, UUID id) {
        return banco.sql(VISIVEIS + " AND e.id = :id")
                .param("conta", contaId).param("id", id).query(EVENTO).optional();
    }

    public Optional<EventoResponse> bloquearEventoProprio(UUID contaId, UUID id) {
        return banco.sql(CONSULTA + """
                WHERE e.conta_id = :conta AND e.id = :id FOR UPDATE OF e
                """).param("conta", contaId).param("id", id).query(EVENTO).optional();
    }

    public void concederLeitura(UUID eventoId, UUID destinatarioId) {
        banco.sql("""
                INSERT INTO calendario.evento_permissao (evento_id, conta_destinataria_id)
                VALUES (?, ?) ON CONFLICT (evento_id, conta_destinataria_id) DO NOTHING
                """).params(eventoId, destinatarioId).update();
    }

    public void revogarLeitura(UUID eventoId, UUID destinatarioId) {
        banco.sql("""
                DELETE FROM calendario.evento_permissao
                WHERE evento_id = ? AND conta_destinataria_id = ?
                """).params(eventoId, destinatarioId).update();
    }

    public Optional<EventoResponse> editar(UUID contaId, UUID id, DadosEvento dados) {
        var comando = banco.sql("""
                UPDATE calendario.evento
                SET titulo = :titulo, descricao = :descricao, inicio = :inicio, fim = :fim,
                    fuso_horario = :fuso, data_dia_inteiro = :data, bloqueia_dia = :bloqueia, cor = :cor,
                    localizacao_id = :local
                WHERE conta_id = :conta AND id = :id
                """).param("conta", contaId).param("id", id);
        return preencher(comando, dados).update() == 1 ? consultar(contaId, id) : Optional.empty();
    }

    public boolean excluir(UUID contaId, UUID id) {
        return banco.sql("DELETE FROM calendario.evento WHERE conta_id = :conta AND id = :id")
                .param("conta", contaId).param("id", id).update() == 1;
    }

    private JdbcClient.StatementSpec preencher(JdbcClient.StatementSpec comando, DadosEvento dados) {
        var horario = dados.horario();
        var dia = dados.diaInteiro();
        return comando.param("titulo", dados.titulo())
                .param("local", dados.localizacaoId())
                .param("descricao", dados.descricao())
                .param("cor", dados.cor())
                .param("inicio", horario == null ? null : horario.inicio().toOffsetDateTime())
                .param("fim", horario == null ? null : horario.fim().toOffsetDateTime())
                .param("fuso", horario == null ? null : horario.inicio().getZone().getId())
                .param("data", dia == null ? null : dia.data())
                .param("bloqueia", dia == null ? null : dia.bloqueiaDia());
    }
}
