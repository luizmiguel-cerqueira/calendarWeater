package luiz.calendarweater.conta.controller;

import jakarta.validation.Valid;
import luiz.calendarweater.conta.dto.LoginRequest;
import luiz.calendarweater.conta.dto.RenovarRequest;
import luiz.calendarweater.conta.dto.TokensResponse;
import luiz.calendarweater.conta.service.ContaService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
public class AutenticacaoController {
    private final ContaService contas;

    public AutenticacaoController(ContaService contas) {
        this.contas = contas;
    }

    @PostMapping("/login")
    public TokensResponse entrar(@Valid @RequestBody LoginRequest dados) {
        return contas.entrar(dados);
    }

    @PostMapping("/renovar")
    public TokensResponse renovar(@Valid @RequestBody RenovarRequest dados) {
        return contas.renovar(dados.tokenRenovacao());
    }

    @PostMapping("/sair")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void sair(@AuthenticationPrincipal Jwt jwt) {
        contas.sair(UUID.fromString(jwt.getSubject()), UUID.fromString(jwt.getClaimAsString("sid")));
    }

    @PostMapping("/sair-todos")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void sairDeTodos(@AuthenticationPrincipal Jwt jwt) {
        contas.sairDeTodos(UUID.fromString(jwt.getSubject()));
    }
}
