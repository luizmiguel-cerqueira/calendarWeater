package luiz.calendarweater.conta.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DesativarContaRequest(@NotBlank @Size(max = 128) String senhaAtual) {
    @Override
    public String toString() {
        return "DesativarContaRequest";
    }
}
