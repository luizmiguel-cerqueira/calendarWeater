package luiz.calendarweater.conta.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public class SessaoRepository {
    private final JdbcClient banco;

    public SessaoRepository(JdbcClient banco) {
        this.banco = banco;
    }

    public record Sessao(UUID id, UUID contaId, Instant expiraEm) {}

    public Sessao criar(UUID contaId, String hash) {
        return banco.sql("""
                INSERT INTO calendario.sessao (conta_id, refresh_token_hash, criado_em, expira_em)
                VALUES (?, ?, statement_timestamp(), statement_timestamp() + interval '720 hours')
                RETURNING id, conta_id, expira_em
                """).params(contaId, hash).query(Sessao.class).single();
    }

    public boolean ativa(UUID contaId, UUID sessaoId) {
        return banco.sql("""
                SELECT EXISTS (
                    SELECT 1 FROM calendario.sessao s JOIN calendario.conta c ON c.id = s.conta_id
                    WHERE s.id = ? AND s.conta_id = ? AND c.ativo
                      AND s.revogado_em IS NULL AND s.expira_em > clock_timestamp()
                )
                """).params(sessaoId, contaId).query(Boolean.class).single();
    }

    public Optional<Sessao> renovar(String hashAtual, String novoHash) {
        // O UPDATE reavalia o hash depois de esperar por uma renovação concorrente.
        return banco.sql("""
                UPDATE calendario.sessao s SET refresh_token_hash = ?
                FROM calendario.conta c
                WHERE s.conta_id = c.id AND c.ativo AND s.refresh_token_hash = ?
                  AND s.revogado_em IS NULL AND s.expira_em > clock_timestamp()
                RETURNING s.id, s.conta_id, s.expira_em
                """).params(novoHash, hashAtual).query(Sessao.class).optional();
    }

    public void revogar(UUID contaId, UUID sessaoId) {
        banco.sql("""
                UPDATE calendario.sessao SET revogado_em = clock_timestamp()
                WHERE conta_id = ? AND id = ? AND revogado_em IS NULL
                """).params(contaId, sessaoId).update();
    }

    public void revogarTodas(UUID contaId) {
        banco.sql("""
                UPDATE calendario.sessao SET revogado_em = clock_timestamp()
                WHERE conta_id = ? AND revogado_em IS NULL
                """).param(contaId).update();
    }
}
