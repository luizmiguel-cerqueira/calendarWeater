package luiz.calendarweater.previsao.client;

public class PrevisaoIndisponivelException extends RuntimeException {
    public enum Motivo {
        SEM_LOCALIZACAO("Informe a localização do evento para consultar a previsão."),
        FORA_DO_ALCANCE("A previsão cobre hoje e os próximos 15 dias no fuso da cidade."),
        TEMPO_ESGOTADO("A Open-Meteo demorou para responder. Tente novamente mais tarde."),
        PROVEDOR_INDISPONIVEL("A Open-Meteo está indisponível. Tente novamente mais tarde."),
        RESPOSTA_INVALIDA("A Open-Meteo retornou uma resposta inválida."),
        SEM_DADOS("Não há dados de precipitação suficientes para o período solicitado.");

        private final String mensagem;

        Motivo(String mensagem) {
            this.mensagem = mensagem;
        }
    }

    private final Motivo motivo;

    public PrevisaoIndisponivelException(Motivo motivo) {
        super(motivo.mensagem);
        this.motivo = motivo;
    }

    public Motivo motivo() {
        return motivo;
    }
}
