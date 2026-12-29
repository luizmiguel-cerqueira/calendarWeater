package luiz.calendarweater.evento;

import luiz.calendarweater.IntegracaoPostgres;
import luiz.calendarweater.conta.dto.ContaResponse;
import luiz.calendarweater.conta.dto.TokensResponse;
import luiz.calendarweater.evento.dto.EventoResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

abstract class EventoIntegracao extends IntegracaoPostgres {
    static final String EVENTOS = "/api/eventos";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    record Conta(UUID id, TokensResponse tokens) {
        MockHttpServletRequestBuilder autorizar(MockHttpServletRequestBuilder pedido) {
            return pedido.header("Authorization", "Bearer " + tokens.tokenAcesso());
        }
    }

    Conta entrar() throws Exception {
        String email = UUID.randomUUID() + "@example.org";
        String senha = "senha de teste local";
        var cadastro = mvc.perform(post("/api/contas").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("nome", "Teste", "email", email, "senha", senha))))
                .andExpect(status().isCreated()).andReturn().getResponse();
        var login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("email", email, "senha", senha))))
                .andExpect(status().isOk()).andReturn().getResponse();
        return new Conta(json.readValue(cadastro.getContentAsByteArray(), ContaResponse.class).id(),
                json.readValue(login.getContentAsByteArray(), TokensResponse.class));
    }

    ResultActions enviar(Conta conta, MockHttpServletRequestBuilder pedido, String corpo) throws Exception {
        return mvc.perform(conta.autorizar(pedido).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    EventoResponse criar(Conta conta, String corpo) throws Exception {
        var resposta = enviar(conta, post(EVENTOS), corpo).andExpect(status().isCreated()).andReturn().getResponse();
        var evento = json.readValue(resposta.getContentAsByteArray(), EventoResponse.class);
        assertEquals(EVENTOS + "/" + evento.id(), resposta.getHeader("Location"));
        assertEquals(conta.id(), evento.contaId());
        return evento;
    }
}
