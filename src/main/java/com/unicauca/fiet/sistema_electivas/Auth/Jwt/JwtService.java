package com.unicauca.fiet.sistema_electivas.Auth.Jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import java.security.Key;
import java.util.Date;
import java.util.function.Function;

@Service
public class JwtService {

    public static final String SECRET = "clave_secreta_super_segura_123456789_INGESIS";

    private Key getSigningKey() {
        return Keys.hmacShaKeyFor(SECRET.getBytes());
    }
    public String generateToken(String username) {
        return Jwts.builder()
                .setSubject(username)
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + 3600000))
                .signWith(getSigningKey(), SignatureAlgorithm.HS256)
                .compact();
    }
    // ===========================
    //   EXTRAER USERNAME
    // ===========================
    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    // ===========================
    //   EXTRAER CLAIM GENÉRICO
    // ===========================
    public <T> T extractClaim(String token, Function<Claims, T> resolver) {
        final Claims claims = extractAllClaims(token);
        return resolver.apply(claims);
    }

    // ===========================
    //   VALIDAR TOKEN COMPLETO
    // ===========================
    public boolean validateToken(String token, String username) {
        final String tokenUser = extractUsername(token);
        return (tokenUser.equals(username) && !isTokenExpired(token));
    }

    // ===========================
    //   REVISAR EXPIRACIÓN
    // ===========================
    private boolean isTokenExpired(String token) {
        return extractExpiration(token).before(new Date());
    }

    private Date extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration);
    }

    // ===========================
    //   LEER TODOS LOS CLAIMS
    // ===========================
    private Claims extractAllClaims(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(getSigningKey()) // clave correcta
                .build()
                .parseClaimsJws(token)          // valida firma automáticamente
                .getBody();
    }
}