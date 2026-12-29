package luiz.calendarweater.evento.service;

public class EventoNaoEncontradoException extends RuntimeException {
    public EventoNaoEncontradoException() {
        super("Evento não encontrado.");
    }
}
