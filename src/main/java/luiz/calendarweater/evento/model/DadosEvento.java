package luiz.calendarweater.evento.model;

import java.util.UUID;

public record DadosEvento(String titulo, String descricao, String cor, UUID localizacaoId,
                          IntervaloEvento horario, DiaInteiro diaInteiro) {

    public DadosEvento {
        if ((horario == null) == (diaInteiro == null)) {
            throw new IllegalArgumentException("Informe um intervalo de horário ou um dia inteiro.");
        }
    }
}
