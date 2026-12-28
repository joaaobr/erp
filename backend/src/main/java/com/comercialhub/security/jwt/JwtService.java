package com.comercialhub.security.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.WeakKeyException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.Objects;
import java.util.UUID;

@Service
public class JwtService {

    static final String CLAIM_TOKEN_USE = "token_use";
    static final String CLAIM_COMPANY_ID = "cid";
    static final String CLAIM_MEMBERSHIP_ID = "mid";

    private final JwtProperties properties;
    private final SecretKey key;
    private final JwtParser parser;
    private final Clock clock;

    @Autowired
    public JwtService(JwtProperties properties) {
        this(properties, Clock.systemUTC());
    }

    JwtService(JwtProperties properties, Clock clock) {
        if (properties == null) {
            throw new IllegalStateException("Configuração JWT ausente");
        }
        if (properties.issuer() == null || properties.issuer().isBlank()) {
            throw new IllegalStateException("app.security.jwt.issuer é obrigatório");
        }
        requirePositive(properties.accessTokenTtl(), "app.security.jwt.access-token-ttl");
        requirePositive(properties.selectionTokenTtl(), "app.security.jwt.selection-token-ttl");
        if (properties.secret() == null || properties.secret().isBlank()) {
            throw new IllegalStateException("app.security.jwt.secret não configurado");
        }
        this.key = decodeKey(properties.secret());
        this.properties = properties;
        this.clock = Objects.requireNonNull(clock, "clock");
        this.parser = Jwts.parser()
                .verifyWith(key)
                .requireIssuer(properties.issuer())
                .build();
    }

    public IssuedToken issueAccessToken(UUID userId, UUID companyId, UUID membershipId) {
        Objects.requireNonNull(companyId, "companyId");
        Objects.requireNonNull(membershipId, "membershipId");
        return issue(userId, companyId, membershipId, TokenType.ACCESS, properties.accessTokenTtl());
    }

    public IssuedToken issueSelectionToken(UUID userId) {
        return issue(userId, null, null, TokenType.COMPANY_SELECTION, properties.selectionTokenTtl());
    }

    public ParsedToken parse(String token) {
        if (token == null || token.isBlank()) {
            throw new JwtException("Token ausente");
        }
        Claims claims = parser.parseSignedClaims(token).getPayload();
        TokenType type = TokenType.fromClaim(claims.get(CLAIM_TOKEN_USE, String.class));
        UUID userId = parseUuid(claims.getSubject(), "sub");

        UUID companyId = null;
        UUID membershipId = null;
        if (type == TokenType.ACCESS) {
            companyId = parseUuid(claims.get(CLAIM_COMPANY_ID, String.class), CLAIM_COMPANY_ID);
            membershipId = parseUuid(claims.get(CLAIM_MEMBERSHIP_ID, String.class), CLAIM_MEMBERSHIP_ID);
        } else if (claims.get(CLAIM_COMPANY_ID) != null || claims.get(CLAIM_MEMBERSHIP_ID) != null) {
            throw new JwtException("Token de seleção não pode carregar vínculo com empresa");
        }

        Date expiration = claims.getExpiration();
        if (expiration == null) {
            throw new JwtException("Token sem expiração");
        }
        return new ParsedToken(userId, companyId, membershipId, type, expiration.toInstant());
    }

    private IssuedToken issue(UUID userId, UUID companyId, UUID membershipId, TokenType type, Duration ttl) {
        Objects.requireNonNull(userId, "userId");
        Instant now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        Instant expiresAt = now.plus(ttl);

        JwtBuilder builder = Jwts.builder()
                .issuer(properties.issuer())
                .subject(userId.toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .claim(CLAIM_TOKEN_USE, type.claimValue());
        if (companyId != null) {
            builder.claim(CLAIM_COMPANY_ID, companyId.toString());
        }
        if (membershipId != null) {
            builder.claim(CLAIM_MEMBERSHIP_ID, membershipId.toString());
        }

        String token = builder.signWith(key).compact();
        return new IssuedToken(token, expiresAt, ttl.getSeconds());
    }

    private static UUID parseUuid(String value, String claimName) {
        if (value == null || value.isBlank()) {
            throw new JwtException("Claim obrigatória ausente: " + claimName);
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            throw new JwtException("Claim com UUID inválido: " + claimName, ex);
        }
    }

    private static SecretKey decodeKey(String secret) {
        try {
            return Keys.hmacShaKeyFor(io.jsonwebtoken.io.Decoders.BASE64.decode(secret));
        } catch (WeakKeyException ex) {
            throw new IllegalStateException(
                    "app.security.jwt.secret deve ser Base64 com pelo menos 32 bytes aleatórios", ex);
        } catch (RuntimeException ex) {
            throw new IllegalStateException("app.security.jwt.secret deve estar em Base64 válido", ex);
        }
    }

    private static void requirePositive(Duration duration, String propertyName) {
        if (duration == null || duration.isZero() || duration.isNegative()) {
            throw new IllegalStateException(propertyName + " deve ser uma duração positiva");
        }
    }
}
