package com.deepquantica.restaurant.security;

import com.deepquantica.restaurant.user.AppUser;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

/**
 * Issues and validates HS256 access tokens.
 * The token's subject is the user id; branch and role claims are informational only,
 * because the filter re-reads them from the database on every request.
 */
@Service
public class JwtService {

    private static final String ISSUER = "restaurant-management";

    private final SecretKey key;
    private final Duration expiration;

    public JwtService(JwtProperties properties) {
        byte[] keyBytes = Decoders.BASE64.decode(properties.secret());
        if (keyBytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET must be a Base64 key of at least 256 bits");
        }
        this.key = Keys.hmacShaKeyFor(keyBytes);
        this.expiration = properties.expiration();
    }

    public String generateToken(AppUser user) {
        return generateToken(user, Instant.now());
    }

    /** Visible for tests (e.g. issuing an already-expired token). */
    public String generateToken(AppUser user, Instant issuedAt) {
        return Jwts.builder()
                .issuer(ISSUER)
                .subject(user.getId().toString())
                .claim("role", user.getRole().name())
                .claim("branchId", user.getBranchId())
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(issuedAt.plus(expiration)))
                .signWith(key)
                .compact();
    }

    /**
     * @return the user id in the token
     * @throws io.jsonwebtoken.ExpiredJwtException if the token has expired
     * @throws JwtException                        if the token is malformed or the signature is invalid
     */
    public Long parseUserId(String token) {
        String subject = Jwts.parser()
                .verifyWith(key)
                .requireIssuer(ISSUER)
                .build()
                .parseSignedClaims(token)
                .getPayload()
                .getSubject();
        try {
            return Long.valueOf(subject);
        } catch (NumberFormatException e) {
            throw new JwtException("Invalid subject");
        }
    }

    public Duration getExpiration() {
        return expiration;
    }
}
