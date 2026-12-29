package luiz.calendarweater.seguranca;

import luiz.calendarweater.conta.dto.TokensResponse;
import luiz.calendarweater.conta.repository.SessaoRepository.Sessao;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class TokenService {
    static final String EMISSOR = "https://calendarweather.local";
    static final String PUBLICO = "calendarweather-api";
    private final SecureRandom aleatorio = new SecureRandom();
    private final JwtEncoder encoder;

    public TokenService(JwtEncoder encoder) {
        this.encoder = encoder;
    }

    public String gerarRenovacao() {
        byte[] bytes = new byte[32];
        aleatorio.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public String hashRenovacao(String token) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public TokensResponse emitir(Sessao sessao, String renovacao) {
        var agora = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        var limite = agora.plus(15, ChronoUnit.MINUTES);
        var expira = sessao.expiraEm().isBefore(limite)
                ? sessao.expiraEm().truncatedTo(ChronoUnit.SECONDS) : limite;
        if (!expira.isAfter(agora)) {
            throw new BadCredentialsException("Sessão expirada.");
        }
        var claims = JwtClaimsSet.builder()
                .issuer(EMISSOR).audience(List.of(PUBLICO))
                .subject(sessao.contaId().toString()).claim("sid", sessao.id().toString())
                .id(UUID.randomUUID().toString()).issuedAt(agora).expiresAt(expira).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        var acesso = encoder.encode(JwtEncoderParameters.from(header, claims));
        return new TokensResponse(acesso.getTokenValue(), expira, renovacao, sessao.expiraEm());
    }
}
