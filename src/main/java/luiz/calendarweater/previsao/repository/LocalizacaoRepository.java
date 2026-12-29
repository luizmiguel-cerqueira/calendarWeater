package luiz.calendarweater.previsao.repository;

import luiz.calendarweater.previsao.model.Localizacao;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public class LocalizacaoRepository {
    private final JdbcClient banco;

    public LocalizacaoRepository(JdbcClient banco) {
        this.banco = banco;
    }

    public UUID salvar(Localizacao local) {
        return banco.sql("""
                INSERT INTO calendario.localizacao (nome, cidade, estado, pais, latitude, longitude, fuso_horario)
                VALUES (:cidade, :cidade, :estado, :pais, :latitude, :longitude, :fusoHorario)
                RETURNING id
                """).paramSource(local).query(UUID.class).single();
    }

    public void excluirSeSemEvento(UUID id) {
        banco.sql("""
                DELETE FROM calendario.localizacao WHERE id = :id
                AND NOT EXISTS (SELECT 1 FROM calendario.evento WHERE localizacao_id = :id)
                """).param("id", id).update();
    }
}
