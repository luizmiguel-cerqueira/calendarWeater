package luiz.calendarweater.conta.repository;

import luiz.calendarweater.conta.dto.ContaResponse;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class ContaRepository {
    private final JdbcClient banco;

    public ContaRepository(JdbcClient banco) {
        this.banco = banco;
    }

    public record Credencial(UUID id, String senhaHash, boolean ativo) {
        @Override
        public String toString() {
            return "Credencial";
        }
    }

    public ContaResponse cadastrar(String nome, String email, String hash) {
        return banco.sql("""
                INSERT INTO calendario.conta (nome, email, senha_hash)
                VALUES (?, lower(?), ?)
                RETURNING id, nome, email, fuso_horario
                """).params(nome, email, hash).query(ContaResponse.class).single();
    }

    public Optional<ContaResponse> consultar(UUID id) {
        return banco.sql("""
                SELECT id, nome, email, fuso_horario FROM calendario.conta WHERE id = ? AND ativo
                """).param(id).query(ContaResponse.class).optional();
    }

    // Serializa novas sessões com mudanças de senha, desativação e logout global.
    public Optional<Credencial> bloquearPorEmail(String email) {
        return banco.sql("""
                SELECT id, senha_hash, ativo FROM calendario.conta
                WHERE lower(btrim(email)) = lower(?) FOR UPDATE
                """).param(email).query(Credencial.class).optional();
    }

    public Optional<Credencial> bloquearPorId(UUID id) {
        return banco.sql("""
                SELECT id, senha_hash, ativo FROM calendario.conta WHERE id = ? FOR UPDATE
                """).param(id).query(Credencial.class).optional();
    }

    public boolean suportaFuso(String fuso) {
        return banco.sql("SELECT EXISTS (SELECT 1 FROM pg_timezone_names WHERE name = ?)")
                .param(fuso).query(Boolean.class).single();
    }

    public Optional<String> bloquearAgenda(UUID id) {
        return banco.sql("""
                SELECT fuso_horario FROM calendario.conta
                WHERE id = ? AND ativo FOR NO KEY UPDATE
                """).param(id).query(String.class).optional();
    }

    public Optional<ContaResponse> alterarFuso(UUID id, String fuso) {
        return banco.sql("""
                UPDATE calendario.conta SET fuso_horario = ? WHERE id = ? AND ativo
                RETURNING id, nome, email, fuso_horario
                """).params(fuso, id).query(ContaResponse.class).optional();
    }

    public void alterarSenha(UUID id, String hash) {
        banco.sql("UPDATE calendario.conta SET senha_hash = ? WHERE id = ?").params(hash, id).update();
    }

    public void desativar(UUID id) {
        banco.sql("UPDATE calendario.conta SET ativo = false WHERE id = ?").param(id).update();
    }
}
