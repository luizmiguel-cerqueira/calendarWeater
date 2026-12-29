package luiz.calendarweater.conta.dto;

import java.util.UUID;

public record ContaResponse(UUID id, String nome, String email, String fusoHorario) {}
