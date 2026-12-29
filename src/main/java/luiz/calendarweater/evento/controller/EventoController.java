package luiz.calendarweater.evento.controller;

import jakarta.validation.Valid;
import luiz.calendarweater.evento.dto.EventoRequest;
import luiz.calendarweater.evento.dto.EventoResponse;
import luiz.calendarweater.evento.model.CampoEventoInvalidoException;
import luiz.calendarweater.evento.service.EventoService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/eventos")
public class EventoController {
    private final EventoService eventos;

    public EventoController(EventoService eventos) {
        this.eventos = eventos;
    }

    @PostMapping
    public ResponseEntity<EventoResponse> criar(@AuthenticationPrincipal Jwt jwt,
                                               @Valid @RequestBody EventoRequest pedido) {
        var criado = eventos.criar(UUID.fromString(jwt.getSubject()), pedido);
        return ResponseEntity.created(URI.create("/api/eventos/" + criado.id())).body(criado);
    }

    @GetMapping
    public List<EventoResponse> listar(@AuthenticationPrincipal Jwt jwt,
                                       @RequestParam(required = false) String inicio,
                                       @RequestParam(required = false) String fim) {
        var contaId = UUID.fromString(jwt.getSubject());
        if (inicio == null && fim == null) {
            return eventos.listar(contaId);
        }
        return eventos.listarPorPeriodo(contaId, data("inicio", inicio), data("fim", fim));
    }

    private LocalDate data(String campo, String valor) {
        if (valor == null) {
            throw new CampoEventoInvalidoException(campo, "Informe as duas datas do período.");
        }
        try {
            return LocalDate.parse(valor);
        } catch (DateTimeParseException ex) {
            throw new CampoEventoInvalidoException(campo, "Use uma data válida no formato AAAA-MM-DD.");
        }
    }

    @GetMapping("/{id}")
    public EventoResponse consultar(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return eventos.consultar(UUID.fromString(jwt.getSubject()), id);
    }

    @PutMapping("/{id}")
    public EventoResponse editar(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                 @Valid @RequestBody EventoRequest pedido) {
        return eventos.editar(UUID.fromString(jwt.getSubject()), id, pedido);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        eventos.excluir(UUID.fromString(jwt.getSubject()), id);
    }

    @PutMapping("/{id}/permissoes/{destinatarioId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void concederLeitura(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                @PathVariable UUID destinatarioId) {
        eventos.concederLeitura(UUID.fromString(jwt.getSubject()), id, destinatarioId);
    }

    @DeleteMapping("/{id}/permissoes/{destinatarioId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revogarLeitura(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                               @PathVariable UUID destinatarioId) {
        eventos.revogarLeitura(UUID.fromString(jwt.getSubject()), id, destinatarioId);
    }
}
