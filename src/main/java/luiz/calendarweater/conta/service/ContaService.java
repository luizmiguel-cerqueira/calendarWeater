package luiz.calendarweater.conta.service;

import luiz.calendarweater.conta.dto.*;
import luiz.calendarweater.conta.repository.ContaRepository;
import luiz.calendarweater.conta.repository.ContaRepository.Credencial;
import luiz.calendarweater.conta.repository.SessaoRepository;
import luiz.calendarweater.seguranca.TokenService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.SQLException;
import java.time.zone.ZoneRulesException;
import java.time.zone.ZoneRulesProvider;
import java.util.Optional;
import java.util.UUID;

@Service
public class ContaService {
    private final ContaRepository contas;
    private final SessaoRepository sessoes;
    private final PasswordEncoder senhas;
    private final TokenService tokens;
    private final String hashAlternativo;

    public ContaService(ContaRepository contas, SessaoRepository sessoes, PasswordEncoder senhas, TokenService tokens) {
        this.contas = contas;
        this.sessoes = sessoes;
        this.senhas = senhas;
        this.tokens = tokens;
        this.hashAlternativo = senhas.encode(UUID.randomUUID().toString());
    }

    public ContaResponse cadastrar(CadastroRequest dados) {
        return contas.cadastrar(dados.nome(), dados.email(), senhas.encode(dados.senha()));
    }

    public ContaResponse consultar(UUID id) {
        return contas.consultar(id).orElseThrow(ContaService::credenciaisInvalidas);
    }

    @Transactional
    public ContaResponse alterarFuso(UUID id, String fuso) {
        if (!ZoneRulesProvider.getAvailableZoneIds().contains(fuso) || !contas.suportaFuso(fuso)) {
            throw new ZoneRulesException("Fuso horário inválido.");
        }
        try {
            return contas.alterarFuso(id, fuso).orElseThrow(ContaService::credenciaisInvalidas);
        } catch (DataIntegrityViolationException erro) {
            // O PostgreSQL recalcula os bloqueios de dia inteiro no mesmo UPDATE.
            if (erro.getMostSpecificCause() instanceof SQLException sql && "23P01".equals(sql.getSQLState())) {
                throw new ConflitoFusoException(erro);
            }
            throw erro;
        }
    }

    @Transactional
    public TokensResponse entrar(LoginRequest dados) {
        UUID contaId = verificarSenha(contas.bloquearPorEmail(dados.email()), dados.senha());
        String renovacao = tokens.gerarRenovacao();
        var sessao = sessoes.criar(contaId, tokens.hashRenovacao(renovacao));
        return tokens.emitir(sessao, renovacao);
    }

    @Transactional
    public TokensResponse renovar(String atual) {
        String novo = tokens.gerarRenovacao();
        var sessao = sessoes.renovar(tokens.hashRenovacao(atual), tokens.hashRenovacao(novo))
                .orElseThrow(ContaService::credenciaisInvalidas);
        return tokens.emitir(sessao, novo);
    }

    public void sair(UUID contaId, UUID sessaoId) {
        sessoes.revogar(contaId, sessaoId);
    }

    @Transactional
    public void sairDeTodos(UUID id) {
        contas.bloquearPorId(id).orElseThrow(ContaService::credenciaisInvalidas);
        sessoes.revogarTodas(id);
    }

    @Transactional
    public void alterarSenha(UUID id, AlterarSenhaRequest dados) {
        verificarSenha(contas.bloquearPorId(id), dados.senhaAtual());
        contas.alterarSenha(id, senhas.encode(dados.novaSenha()));
        sessoes.revogarTodas(id);
    }

    @Transactional
    public void desativar(UUID id, String senhaAtual) {
        verificarSenha(contas.bloquearPorId(id), senhaAtual);
        contas.desativar(id);
        sessoes.revogarTodas(id);
    }

    private UUID verificarSenha(Optional<Credencial> conta, String senha) {
        // Executa a mesma verificação custosa mesmo quando o e-mail não existe.
        String hash = conta.map(Credencial::senhaHash).orElse(hashAlternativo);
        if (!senhas.matches(senha, hash)) {
            throw credenciaisInvalidas();
        }
        return conta.filter(Credencial::ativo).map(Credencial::id).orElseThrow(ContaService::credenciaisInvalidas);
    }

    private static BadCredentialsException credenciaisInvalidas() {
        return new BadCredentialsException("Credenciais inválidas.");
    }
}
