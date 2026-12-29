package luiz.calendarweater.evento.dto;

import jakarta.validation.Valid;
import luiz.calendarweater.previsao.model.Localizacao;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.OffsetDateTime;

public record EventoRequest(
        @NotBlank(message = "Informe o título.")
        @Size(max = 200, message = "Use até 200 caracteres no título.")
        @Pattern(regexp = "[^\\x00]*", message = "O título contém um caractere inválido.") String titulo,
        @Pattern(regexp = "[^\\x00]*", message = "A descrição contém um caractere inválido.") String descricao,
        OffsetDateTime inicio,
        OffsetDateTime fim,
        @Size(max = 64, message = "Use até 64 caracteres no fuso horário.") String fusoHorario,
        LocalDate dataDiaInteiro,
        Boolean bloqueiaDia,
        @Valid Localizacao localizacao,
        @Pattern(regexp = "#[0-9a-fA-F]{6}", message = "Use uma cor hexadecimal como #2876D2.") String cor) {

    public EventoRequest {
        titulo = titulo == null ? null : titulo.strip();
    }
}
