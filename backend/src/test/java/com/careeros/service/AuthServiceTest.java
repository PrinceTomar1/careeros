package com.careeros.service;

import com.careeros.dto.auth.AuthResponse;
import com.careeros.dto.auth.LoginRequest;
import com.careeros.dto.auth.RegisterRequest;
import com.careeros.entity.User;
import com.careeros.exception.ApiExceptions.ConflictException;
import com.careeros.exception.ApiExceptions.UnauthorizedException;
import com.careeros.repository.UserRepository;
import com.careeros.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock UserRepository userRepository;

    final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    final JwtService jwtService = new JwtService("unit-test-secret-that-is-long-enough-for-hs512-signing-0123456789abcdef", 60);
    AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, passwordEncoder, jwtService);
    }

    @Test
    void registerNormalisesEmailHashesPasswordAndIssuesAValidToken() {
        when(userRepository.existsByEmail("jane@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(UUID.randomUUID());
            return u;
        });

        AuthResponse response = authService.register(new RegisterRequest("  Jane@Example.COM ", "s3cretPass!", " Jane Doe "));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("jane@example.com");
        assertThat(saved.getValue().getFullName()).isEqualTo("Jane Doe");
        assertThat(saved.getValue().getPasswordHash()).isNotEqualTo("s3cretPass!");
        assertThat(passwordEncoder.matches("s3cretPass!", saved.getValue().getPasswordHash())).isTrue();

        assertThat(jwtService.isTokenValid(response.token())).isTrue();
        assertThat(jwtService.extractUserId(response.token())).isEqualTo(response.userId());
        assertThat(jwtService.extractEmail(response.token())).isEqualTo("jane@example.com");
    }

    @Test
    void registerRejectsAnExistingEmailRegardlessOfCase() {
        when(userRepository.existsByEmail("jane@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(new RegisterRequest("JANE@example.com", "s3cretPass!", "Jane")))
                .isInstanceOf(ConflictException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void loginSucceedsWithTheRightPasswordAndAnyEmailCasing() {
        User user = User.builder().id(UUID.randomUUID()).email("jane@example.com")
                .passwordHash(passwordEncoder.encode("s3cretPass!")).fullName("Jane").build();
        when(userRepository.findByEmail("jane@example.com")).thenReturn(Optional.of(user));

        AuthResponse response = authService.login(new LoginRequest(" Jane@Example.com", "s3cretPass!"));

        assertThat(response.userId()).isEqualTo(user.getId());
        assertThat(jwtService.isTokenValid(response.token())).isTrue();
    }

    @Test
    void wrongPasswordAndUnknownEmailGiveTheSameError() {
        User user = User.builder().id(UUID.randomUUID()).email("jane@example.com")
                .passwordHash(passwordEncoder.encode("s3cretPass!")).fullName("Jane").build();
        when(userRepository.findByEmail("jane@example.com")).thenReturn(Optional.of(user));
        when(userRepository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("jane@example.com", "wrong")))
                .isInstanceOf(UnauthorizedException.class).hasMessage("Invalid email or password");
        assertThatThrownBy(() -> authService.login(new LoginRequest("nobody@example.com", "whatever")))
                .isInstanceOf(UnauthorizedException.class).hasMessage("Invalid email or password");
    }

    @Test
    void tokenSignedWithADifferentSecretIsRejected() {
        JwtService attacker = new JwtService("a-completely-different-secret-that-is-also-long-enough-0123456789", 60);
        String forged = attacker.generateToken(UUID.randomUUID(), "evil@example.com");

        assertThat(jwtService.isTokenValid(forged)).isFalse();
    }

    @Test
    void expiredTokenIsRejected() {
        JwtService shortLived = new JwtService("unit-test-secret-that-is-long-enough-for-hs512-signing-0123456789abcdef", -1);
        String expired = shortLived.generateToken(UUID.randomUUID(), "jane@example.com");

        assertThat(jwtService.isTokenValid(expired)).isFalse();
    }
}
