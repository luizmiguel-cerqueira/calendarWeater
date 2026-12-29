package luiz.calendarweater.conta.controller;

import jakarta.validation.Valid;
import luiz.calendarweater.conta.dto.*;
import luiz.calendarweater.conta.service.ContaService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/contas")
public class ContaController {
    private final ContaService contas;

    public ContaController(ContaService contas) {
        this.contas = contas;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ContaResponse cadastrar(@Valid @RequestBody CadastroRequest dados) {
        return contas.cadastrar(dados);
    }

    @GetMapping("/me")
    public ContaResponse consultar(@AuthenticationPrincipal Jwt jwt) {
        return contas.consultar(UUID.fromString(jwt.getSubject()));
    }

    @PutMapping("/me/fuso-horario")
    public ContaResponse alterarFuso(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AlterarFusoRequest dados) {
        return contas.alterarFuso(UUID.fromString(jwt.getSubject()), dados.fusoHorario());
    }

    @PutMapping("/me/senha")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void alterarSenha(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AlterarSenhaRequest dados) {
        contas.alterarSenha(UUID.fromString(jwt.getSubject()), dados);
    }

    @PostMapping("/me/desativar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desativar(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody DesativarContaRequest dados) {
        contas.desativar(UUID.fromString(jwt.getSubject()), dados.senhaAtual());
    }
}
