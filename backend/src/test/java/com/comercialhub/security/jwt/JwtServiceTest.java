package com.comercialhub.security.jwt;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = Base64.getEncoder().encodeToString(
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
                    .getBytes(StandardCharsets.UTF_8));

    private static final JwtProperties PROPERTIES = new JwtProperties(
            "comercial-hub", SECRET, Duration.ofHours(2), Duration.ofMinutes(10));

    private final JwtService jwtService = new JwtService(PROPERTIES);

    @Test
    void issuesAndParsesAccessTokenWithTenantClaims() {
        UUID userId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        UUID membershipId = UUID.randomUUID();
        Instant before = Instant.now();

        IssuedToken issued = jwtService.issueAccessToken(userId, companyId, membershipId);

        assertThat(issued.token()).isNotBlank();
        assertThat(issued.expiresInSeconds()).isEqualTo(7200);
        assertThat(issued.expiresAt()).isAfter(before.plus(Duration.ofMinutes(119)));

        ParsedToken parsed = jwtService.parse(issued.token());
        assertThat(parsed.type()).isEqualTo(TokenType.ACCESS);
        assertThat(parsed.userId()).isEqualTo(userId);
        assertThat(parsed.companyId()).isEqualTo(companyId);
        assertThat(parsed.membershipId()).isEqualTo(membershipId);
        assertThat(parsed.expiresAt()).isEqualTo(issued.expiresAt());
    }

    @Test
    void issuesSelectionTokenWithoutTenantClaims() {
        UUID userId = UUID.randomUUID();
        Instant before = Instant.now();

        IssuedToken issued = jwtService.issueSelectionToken(userId);

        assertThat(issued.expiresInSeconds()).isEqualTo(600);
        assertThat(issued.expiresAt()).isBetween(
                before.plus(Duration.ofMinutes(9)), before.plus(Duration.ofMinutes(11)));

        ParsedToken parsed = jwtService.parse(issued.token());
        assertThat(parsed.type()).isEqualTo(TokenType.COMPANY_SELECTION);
        assertThat(parsed.userId()).isEqualTo(userId);
        assertThat(parsed.companyId()).isNull();
        assertThat(parsed.membershipId()).isNull();
    }

    @Test
    void rejectsExpiredToken() {
        Clock threeHoursAgo = Clock.fixed(Instant.now().minus(Duration.ofHours(3)), ZoneOffset.UTC);
        JwtService pastIssuer = new JwtService(PROPERTIES, threeHoursAgo);

        IssuedToken expired = pastIssuer.issueAccessToken(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

        assertThatThrownBy(() -> jwtService.parse(expired.token()))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void rejectsTamperedToken() {
        IssuedToken issued = jwtService.issueAccessToken(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        String token = issued.token();
        String tampered = token.substring(0, token.length() - 4) + "AAAA";

        assertThatThrownBy(() -> jwtService.parse(tampered))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsTokenFromAnotherIssuer() {
        JwtService otherIssuer = new JwtService(new JwtProperties(
                "outro-emissor", SECRET, Duration.ofHours(2), Duration.ofMinutes(10)));
        IssuedToken issued = otherIssuer.issueAccessToken(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

        assertThatThrownBy(() -> jwtService.parse(issued.token()))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsBlankOrMalformedToken() {
        assertThatThrownBy(() -> jwtService.parse(null)).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> jwtService.parse("   ")).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> jwtService.parse("isto-nao-e-um-jwt")).isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsInvalidJwtConfigurationAtStartup() {
        String weakSecret = Base64.getEncoder().encodeToString("curto".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> new JwtService(null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtService(new JwtProperties(
                "comercial-hub", weakSecret, Duration.ofHours(2), Duration.ofMinutes(10))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
        assertThatThrownBy(() -> new JwtService(new JwtProperties(
                "comercial-hub", "isto-nao-e-base64!!!", Duration.ofHours(2), Duration.ofMinutes(10))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Base64");
        assertThatThrownBy(() -> new JwtService(new JwtProperties(
                " ", SECRET, Duration.ofHours(2), Duration.ofMinutes(10))))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtService(new JwtProperties(
                "comercial-hub", SECRET, Duration.ZERO, Duration.ofMinutes(10))))
                .isInstanceOf(IllegalStateException.class);
    }
}
