package com.example.bankingmanagement.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

@Service
public class JwtService {

    @Value("${app.jwt.secret:}")
    private String secretKey;

    private SecretKey signingKey;

    /**
     * Uses APP_JWT_SECRET (Base64, at least 256 bits). Without one, a random key is made at start-up:
     * that is safe, but everyone has to sign in again after each restart.
     */
    @jakarta.annotation.PostConstruct
    void initKey() {
        if (secretKey == null || secretKey.isBlank()) {
            byte[] random = new byte[64];
            new java.security.SecureRandom().nextBytes(random);
            signingKey = Keys.hmacShaKeyFor(random);
            org.slf4j.LoggerFactory.getLogger(JwtService.class).warn(
                    "APP_JWT_SECRET is not set: using a random signing key. Sign-ins end when the server restarts.");
            return;
        }
        byte[] keyBytes = Decoders.BASE64.decode(secretKey);
        if (keyBytes.length < 32) {
            throw new IllegalStateException("APP_JWT_SECRET must be at least 256 bits (32 bytes, Base64 encoded).");
        }
        signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    @Value("${app.jwt.expiration-ms:86400000}")
    private long jwtExpirationMs;

    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    public String generateToken(UserDetails userDetails, String role, Long customerId) {
        Map<String, Object> extraClaims = new HashMap<>();
        extraClaims.put("role", role);
        if (customerId != null) {
            extraClaims.put("customerId", customerId);
        }
        return Jwts.builder()
                .claims(extraClaims)
                .subject(userDetails.getUsername())
                .issuedAt(new Date(System.currentTimeMillis()))
                .expiration(new Date(System.currentTimeMillis() + jwtExpirationMs))
                .signWith(getSigningKey())
                .compact();
    }

    public boolean isTokenValid(String token, UserDetails userDetails) {
        final String username = extractUsername(token);
        return username.equals(userDetails.getUsername()) && !isTokenExpired(token);
    }

    private boolean isTokenExpired(String token) {
        return extractClaim(token, Claims::getExpiration).before(new Date());
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private SecretKey getSigningKey() {
        return signingKey;
    }

    /** True when the token was issued before the given moment (second precision, like the token). */
    public boolean issuedBefore(String token, java.time.LocalDateTime moment) {
        if (moment == null) {
            return false;
        }
        Date issuedAt = extractClaim(token, Claims::getIssuedAt);
        long issuedSec = issuedAt.getTime() / 1000;
        long momentSec = moment.atZone(java.time.ZoneId.systemDefault()).toEpochSecond();
        return issuedSec < momentSec;
    }
}
