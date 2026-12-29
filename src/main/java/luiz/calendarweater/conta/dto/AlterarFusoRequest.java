package luiz.calendarweater.conta.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AlterarFusoRequest(@NotBlank @Size(max = 64) String fusoHorario) {}
