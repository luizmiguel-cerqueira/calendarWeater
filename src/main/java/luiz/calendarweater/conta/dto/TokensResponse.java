package luiz.calendarweater.conta.dto;

import java.time.Instant;

public record TokensResponse(String tokenAcesso, Instant acessoExpiraEm,
                             String tokenRenovacao, Instant sessaoExpiraEm) {
    @Override
    public String toString() {
        return "TokensResponse";
    }
}
