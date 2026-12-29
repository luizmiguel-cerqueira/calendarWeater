package luiz.calendarweater.conta.controller;

import luiz.calendarweater.conta.service.ConflitoFusoException;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.zone.ZoneRulesException;

@Order(-1)
@RestControllerAdvice(basePackageClasses = ContaController.class)
public class ContaExceptionHandler {

    @ExceptionHandler(ZoneRulesException.class)
    ProblemDetail fusoInvalido() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Informe um fuso válido, como America/Sao_Paulo.");
    }

    @ExceptionHandler(ConflitoFusoException.class)
    ProblemDetail conflitoFuso(ConflitoFusoException erro) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, erro.getMessage());
    }

    @ExceptionHandler(BadCredentialsException.class)
    ProblemDetail credenciaisInvalidas() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Credenciais inválidas.");
    }

    @ExceptionHandler(DuplicateKeyException.class)
    ProblemDetail emailDuplicado() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "E-mail já cadastrado.");
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    ProblemDetail dadosInvalidos() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Verifique os campos enviados.");
    }
}
