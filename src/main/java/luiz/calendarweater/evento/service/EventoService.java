package luiz.calendarweater.evento.service;

import luiz.calendarweater.conta.repository.ContaRepository;
import luiz.calendarweater.evento.dto.EventoRequest;
import luiz.calendarweater.evento.dto.EventoResponse;
import luiz.calendarweater.evento.model.CampoEventoInvalidoException;
import luiz.calendarweater.evento.model.DadosEvento;
import luiz.calendarweater.evento.model.DiaInteiro;
import luiz.calendarweater.evento.model.IntervaloEvento;
import luiz.calendarweater.evento.repository.EventoRepository;
import luiz.calendarweater.previsao.model.Localizacao;
import luiz.calendarweater.previsao.repository.LocalizacaoRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class EventoService {
    private final EventoRepository eventos;
    private final ContaRepository contas;

    private final LocalizacaoRepository locais;

    public EventoService(EventoRepository eventos, ContaRepository contas, LocalizacaoRepository locais) {
        this.eventos = eventos;
        this.contas = contas;
        this.locais = locais;
    }

    @Transactional
    public EventoResponse criar(UUID contaId, EventoRequest pedido) {
        var fuso = bloquearAgenda(contaId);
        return eventos.criar(contaId, preparar(pedido, fuso, salvarLocal(pedido.localizacao())));
    }

    public List<EventoResponse> listar(UUID contaId) {
        return eventos.listar(contaId);
    }

    public List<EventoResponse> listarPorPeriodo(UUID contaId, LocalDate inicio, LocalDate fim) {
        validarAno("inicio", inicio);
        validarAno("fim", fim);
        if (fim.isBefore(inicio)) {
            throw new CampoEventoInvalidoException("fim", "A data final não pode ser anterior à inicial.");
        }
        return eventos.listarPorPeriodo(contaId, inicio, fim, fusoConta(contaId));
    }

    public EventoResponse consultar(UUID contaId, UUID id) {
        return eventos.consultar(contaId, id).orElseThrow(EventoNaoEncontradoException::new);
    }

    @Transactional
    public EventoResponse editar(UUID contaId, UUID id, EventoRequest pedido) {
        var fuso = bloquearAgenda(contaId);
        var atual = bloquearEventoProprio(contaId, id);
        var localId = Objects.equals(pedido.localizacao(), atual.localizacao())
                ? atual.localizacaoId() : salvarLocal(pedido.localizacao());
        var dados = preparar(pedido, atual.fusoHorario() == null ? fuso : atual.fusoHorario(), localId);
        var editado = eventos.editar(contaId, id, dados).orElseThrow(EventoNaoEncontradoException::new);
        if (atual.localizacaoId() != null && !atual.localizacaoId().equals(localId)) {
            locais.excluirSeSemEvento(atual.localizacaoId());
        }
        return editado;
    }

    private UUID salvarLocal(Localizacao local) {
        if (local == null) {
            return null;
        }
        if (!ZoneId.getAvailableZoneIds().contains(local.fusoHorario())) {
            throw new CampoEventoInvalidoException("localizacao.fusoHorario", "Fuso da cidade inválido.");
        }
        return locais.salvar(local);
    }

    @Transactional
    public void excluir(UUID contaId, UUID id) {
        var atual = bloquearEventoProprio(contaId, id);
        if (!eventos.excluir(contaId, id)) {
            throw new EventoNaoEncontradoException();
        }
        if (atual.localizacaoId() != null) {
            locais.excluirSeSemEvento(atual.localizacaoId());
        }
    }

    @Transactional
    public void concederLeitura(UUID contaId, UUID id, UUID destinatarioId) {
        bloquearEventoProprio(contaId, id);
        if (contaId.equals(destinatarioId)) {
            throw new CampoEventoInvalidoException("destinatarioId", "O proprietário já tem acesso ao evento.");
        }
        if (contas.consultar(destinatarioId).isEmpty()) {
            throw new CampoEventoInvalidoException("destinatarioId", "Informe uma conta destinatária ativa.");
        }
        eventos.concederLeitura(id, destinatarioId);
    }

    @Transactional
    public void revogarLeitura(UUID contaId, UUID id, UUID destinatarioId) {
        bloquearEventoProprio(contaId, id);
        eventos.revogarLeitura(id, destinatarioId);
    }

    private EventoResponse bloquearEventoProprio(UUID contaId, UUID id) {
        return eventos.bloquearEventoProprio(contaId, id).orElseThrow(EventoNaoEncontradoException::new);
    }

    // Ordena gravações da mesma conta até o commit. A restrição evento_sem_conflito
    // compara a reserva com as demais linhas, inclusive quando o próprio evento muda.
    private String bloquearAgenda(UUID contaId) {
        return contas.bloquearAgenda(contaId).orElseThrow(() -> new BadCredentialsException("Conta inativa."));
    }

    private void validarAno(String campo, LocalDate data) {
        if (data.getYear() < 1 || data.getYear() > 9999) {
            throw new CampoEventoInvalidoException(campo, "Informe um ano entre 0001 e 9999.");
        }
    }

    private DadosEvento preparar(EventoRequest pedido, String fusoPadrao, UUID localId) {
        if (pedido.dataDiaInteiro() != null) {
            validarAno("dataDiaInteiro", pedido.dataDiaInteiro());
            if (pedido.bloqueiaDia() == null) {
                throw new CampoEventoInvalidoException("bloqueiaDia", "Informe se o evento bloqueia o dia.");
            }
            if (pedido.inicio() != null || pedido.fim() != null || pedido.fusoHorario() != null) {
                throw new CampoEventoInvalidoException("dataDiaInteiro", "Remova os horários e o fuso para usar dia inteiro.");
            }
            var dia = new DiaInteiro(pedido.dataDiaInteiro(), pedido.bloqueiaDia());
            return new DadosEvento(pedido.titulo(), pedido.descricao(), pedido.cor(), localId, null, dia);
        }

        if (pedido.bloqueiaDia() != null) {
            throw new CampoEventoInvalidoException("bloqueiaDia", "Use bloqueiaDia somente com dataDiaInteiro.");
        }
        if (pedido.inicio() == null || pedido.fim() == null) {
            throw new CampoEventoInvalidoException(pedido.inicio() == null ? "inicio" : "fim",
                    "Informe início e fim ou escolha um evento de dia inteiro.");
        }
        validarAno("inicio", pedido.inicio().toLocalDate());
        validarAno("fim", pedido.fim().toLocalDate());
        var fuso = resolverFuso(pedido.fusoHorario(), fusoPadrao);
        var horario = new IntervaloEvento(pedido.inicio().atZoneSameInstant(fuso), pedido.fim().atZoneSameInstant(fuso));
        return new DadosEvento(pedido.titulo(), pedido.descricao(), pedido.cor(), localId, horario, null);
    }

    private ZoneId resolverFuso(String informado, String fusoPadrao) {
        if (informado != null) {
            if (!ZoneId.getAvailableZoneIds().contains(informado) || !contas.suportaFuso(informado)) {
                throw new CampoEventoInvalidoException("fusoHorario", "Informe um fuso válido, como America/Sao_Paulo.");
            }
            return ZoneId.of(informado);
        }
        return ZoneId.of(fusoPadrao);
    }

    private ZoneId fusoConta(UUID contaId) {
        var conta = contas.consultar(contaId).orElseThrow(() -> new BadCredentialsException("Conta inativa."));
        return ZoneId.of(conta.fusoHorario());
    }
}
