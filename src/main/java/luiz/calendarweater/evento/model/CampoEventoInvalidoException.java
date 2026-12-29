package luiz.calendarweater.evento.model;

public class CampoEventoInvalidoException extends IllegalArgumentException {
    private final String campo;

    public CampoEventoInvalidoException(String campo, String mensagem) {
        super(mensagem);
        this.campo = campo;
    }

    public String campo() {
        return campo;
    }
}
