package br.com.virarua.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtValidationException;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokensTest {
    private final SecurityConfig config = new SecurityConfig();
    private final SecretKey key = config.jwtKey("");
    private final JwtEncoder encoder = config.jwtEncoder(key);
    private final JwtDecoder decoder = config.jwtDecoder(key);
    private final JwtTokens tokens = new JwtTokens(encoder, 60);

    @Test
    void issuesTokenWithExpectedIdentityAndLifetime() {
        var jwt = decoder.decode(tokens.issue(42).getTokenValue());

        assertThat(jwt.getSubject()).isEqualTo("42");
        assertThat(jwt.getAudience()).containsExactly(JwtTokens.AUDIENCE);
        assertThat(jwt.getId()).isNotBlank();
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofHours(1));
    }

    @Test
    void rejectsExpiredTokens() {
        Instant now = Instant.now();
        var token = signed(JwtTokens.ISSUER, JwtTokens.AUDIENCE, now.minusSeconds(1));

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void rejectsMissingExpiryOrDifferentIssuerAndAudience() {
        Instant future = Instant.now().plusSeconds(60);

        assertThatThrownBy(() -> decoder.decode(signed(JwtTokens.ISSUER, JwtTokens.AUDIENCE, null)))
            .isInstanceOf(JwtValidationException.class);
        assertThatThrownBy(() -> decoder.decode(signed("outro-emissor", JwtTokens.AUDIENCE, future)))
            .isInstanceOf(JwtValidationException.class);
        assertThatThrownBy(() -> decoder.decode(signed(JwtTokens.ISSUER, "outra-api", future)))
            .isInstanceOf(JwtValidationException.class);
    }

    private String signed(String issuer, String audience, Instant expiresAt) {
        var header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        var claims = JwtClaimsSet.builder()
            .subject("42")
            .issuer(issuer)
            .audience(List.of(audience))
            .issuedAt(Instant.now().minusSeconds(120));
        if (expiresAt != null) claims.expiresAt(expiresAt);
        return encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }
}
