package luiz.calendarweater.conta.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AlterarSenhaRequest(
        @NotBlank @Size(max = 128) String senhaAtual,
        @NotBlank @Size(min = 12, max = 128) String novaSenha) {

    @Override
    public String toString() {
        return "AlterarSenhaRequest";
    }
}
