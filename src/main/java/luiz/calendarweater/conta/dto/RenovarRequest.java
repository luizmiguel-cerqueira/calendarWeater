package luiz.calendarweater.conta.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RenovarRequest(@NotBlank @Size(max = 128) String tokenRenovacao) {
    @Override
    public String toString() {
        return "RenovarRequest";
    }
}
