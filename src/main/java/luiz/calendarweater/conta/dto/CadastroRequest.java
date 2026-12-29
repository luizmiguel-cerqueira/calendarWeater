package luiz.calendarweater.conta.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CadastroRequest(
        @NotBlank @Size(max = 150) String nome,
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(min = 12, max = 128) String senha) {

    public CadastroRequest {
        nome = nome == null ? null : nome.strip();
        email = email == null ? null : email.strip();
    }

    @Override
    public String toString() {
        return "CadastroRequest";
    }
}
