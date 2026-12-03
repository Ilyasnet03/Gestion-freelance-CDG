package com.cdg.freelance.identity.security;

import com.cdg.freelance.identity.entity.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Émission (identity-service) et validation (tous les services) des JWT signés avec le secret partagé. */
@Service
public class JwtService {

    @Value("${application.security.jwt.secret-key}")
    private String secretKey;

    @Value("${application.security.jwt.expiration:86400000}")
    private long jwtExpiration;

    private SecretKey getSigningKey() {
        byte[] keyBytes = secretKey.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException("La clé JWT doit contenir au moins 32 octets");
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }

    public String generateToken(Long id, String email, String role, String nom, String prenom) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("id", id);
        claims.put("role", role);
        claims.put("nom", nom);
        claims.put("prenom", prenom);
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .claims(claims)
                .subject(email)
                .issuedAt(new Date(now))
                .expiration(new Date(now + jwtExpiration))
                .signWith(getSigningKey())
                .compact();
    }

    /** Retourne l'utilisateur décrit par le jeton, ou vide si le jeton est invalide ou expiré. */
    public Optional<UserPrincipal> parse(String token) {
        try {
            Claims claims = Jwts.parser().verifyWith(getSigningKey()).build()
                    .parseSignedClaims(token).getPayload();
            Object id = claims.get("id");
            Object role = claims.get("role");
            if (!(id instanceof Number) || role == null) {
                return Optional.empty();
            }
            return Optional.of(new UserPrincipal(((Number) id).longValue(), claims.getSubject(),
                    (String) claims.get("nom"), (String) claims.get("prenom"),
                    Role.valueOf(role.toString()), true));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
