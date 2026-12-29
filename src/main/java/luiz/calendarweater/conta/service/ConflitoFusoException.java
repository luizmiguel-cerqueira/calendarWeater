package luiz.calendarweater.conta.service;

public class ConflitoFusoException extends RuntimeException {
    public ConflitoFusoException(Throwable causa) {
        super("A mudança de fuso criaria um conflito de horários. O fuso anterior foi mantido.", causa);
    }
}
