package luiz.calendarweater.previsao.controller;

import luiz.calendarweater.previsao.dto.PrevisaoResponse;
import luiz.calendarweater.previsao.model.Localizacao;
import luiz.calendarweater.previsao.service.PrevisaoService;
import luiz.calendarweater.evento.model.CampoEventoInvalidoException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class PrevisaoController {
    private final PrevisaoService previsao;

    public PrevisaoController(PrevisaoService previsao) {
        this.previsao = previsao;
    }

    public record BuscaResponse(List<Localizacao> cidades, String fonte, String dados) {}

    @GetMapping("/localizacoes")
    public BuscaResponse buscar(@RequestParam String cidade) {
        if (cidade.isBlank() || cidade.length() > 150) {
            throw new CampoEventoInvalidoException("cidade", "Informe uma cidade de até 150 caracteres.");
        }
        return new BuscaResponse(previsao.buscar(cidade), "https://open-meteo.com/", "https://www.geonames.org/");
    }

    @GetMapping("/eventos/{id}/previsao")
    public PrevisaoResponse consultar(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return previsao.consultar(UUID.fromString(jwt.getSubject()), id);
    }
}
