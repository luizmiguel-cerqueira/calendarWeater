package luiz.calendarweater.evento.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import luiz.calendarweater.previsao.model.Localizacao;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record EventoResponse(
        UUID id,
        UUID contaId,
        boolean compartilhadoComigo,
        boolean ocupaHorario,
        String titulo,
        String descricao,
        Instant inicio,
        Instant fim,
        String fusoHorario,
        LocalDate dataDiaInteiro,
        Boolean bloqueiaDia,
        String cor,
        @JsonIgnore UUID localizacaoId,
        Localizacao localizacao,
        Instant criadoEm,
        Instant atualizadoEm) {}
