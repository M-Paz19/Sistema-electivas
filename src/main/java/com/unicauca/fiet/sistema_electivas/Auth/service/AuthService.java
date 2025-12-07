package com.unicauca.fiet.sistema_electivas.Auth.service;

import com.unicauca.fiet.sistema_electivas.Auth.Jwt.JwtService;
import com.unicauca.fiet.sistema_electivas.Auth.dto.AuthResponse;
import com.unicauca.fiet.sistema_electivas.Auth.dto.LoginRequest;
import com.unicauca.fiet.sistema_electivas.common.exception.AuthException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthResponse login(LoginRequest loginRequest) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            loginRequest.getUsername(),
                            loginRequest.getPassword()
                    )
            );

            String token = jwtService.generateToken(loginRequest.getUsername());

            return AuthResponse.builder()
                    .token(token)
                    .build();

        } catch (BadCredentialsException e) {
            throw new AuthException("Usuario o contraseña incorrectos");
        } catch (Exception e) {
            throw new AuthException("Error durante la autenticación");
        }
    }
}
