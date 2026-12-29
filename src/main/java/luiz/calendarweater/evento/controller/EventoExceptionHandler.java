package luiz.calendarweater.evento.controller;

import luiz.calendarweater.evento.model.CampoEventoInvalidoException;
import luiz.calendarweater.evento.service.EventoNaoEncontradoException;
import luiz.calendarweater.previsao.client.PrevisaoIndisponivelException;
import luiz.calendarweater.previsao.controller.PrevisaoController;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.sql.SQLException;
import java.util.Map;
import java.util.TreeMap;
import tools.jackson.core.JacksonException;

@Order(-1)
@RestControllerAdvice(basePackageClasses = {EventoController.class, PrevisaoController.class})
public class EventoExceptionHandler {
    @ExceptionHandler(PrevisaoIndisponivelException.class)
    ProblemDetail indisponivel(PrevisaoIndisponivelException erro) {
        var status = switch (erro.motivo()) {
            case SEM_LOCALIZACAO, FORA_DO_ALCANCE -> HttpStatus.UNPROCESSABLE_CONTENT;
            case TEMPO_ESGOTADO -> HttpStatus.GATEWAY_TIMEOUT;
            case RESPOSTA_INVALIDA -> HttpStatus.BAD_GATEWAY;
            case PROVEDOR_INDISPONIVEL, SEM_DADOS -> HttpStatus.SERVICE_UNAVAILABLE;
        };
        var problema = ProblemDetail.forStatusAndDetail(status, erro.getMessage());
        problema.setProperty("motivo", erro.motivo().name());
        return problema;
    }

    @ExceptionHandler(EventoNaoEncontradoException.class)
    ProblemDetail naoEncontrado(EventoNaoEncontradoException erro) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, erro.getMessage());
    }

    private ProblemDetail invalidos(Map<String, String> erros) {
        var problema = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Verifique os campos indicados.");
        problema.setProperty("erros", erros);
        return problema;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail camposInvalidos(MethodArgumentNotValidException erro) {
        var campos = new TreeMap<String, String>();
        for (var campo : erro.getBindingResult().getFieldErrors()) {
            campos.putIfAbsent(campo.getField(), campo.getDefaultMessage());
        }
        return invalidos(campos);
    }

    @ExceptionHandler(CampoEventoInvalidoException.class)
    ProblemDetail campoInvalido(CampoEventoInvalidoException erro) {
        return invalidos(Map.of(erro.campo(), erro.getMessage()));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail idInvalido(MethodArgumentTypeMismatchException erro) {
        return invalidos(Map.of(erro.getName(), "Informe um UUID válido."));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail corpoInvalido(HttpMessageNotReadableException erro) {
        if (erro.getCause() instanceof JacksonException json && !json.getPath().isEmpty()) {
            String campo = json.getPath().getFirst().getPropertyName();
            String mensagem = switch (campo) {
                case "inicio", "fim" -> "Informe data e hora com deslocamento, como 2027-04-12T09:00:00-03:00.";
                case "dataDiaInteiro" -> "Use uma data válida no formato AAAA-MM-DD.";
                case "bloqueiaDia" -> "Informe true ou false.";
                case "titulo", "descricao", "cor", "fusoHorario" -> "Informe um texto.";
                case null, default -> null;
            };
            if (mensagem != null) {
                return invalidos(Map.of(campo, mensagem));
            }
        }
        return invalidos(Map.of("corpo", "Envie um objeto JSON válido."));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail conflito(DataIntegrityViolationException erro) {
        if (erro.getMostSpecificCause() instanceof SQLException sql && "23P01".equals(sql.getSQLState())) {
            return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "O horário já está reservado.");
        }
        if (erro.getMostSpecificCause() instanceof SQLException sql && "23514".equals(sql.getSQLState())) {
            return invalidos(Map.of("corpo", "Verifique os dados e a duração do evento."));
        }
        throw erro;
    }
}
