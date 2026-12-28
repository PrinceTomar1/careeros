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
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock UserRepository userRepository;

    final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    final JwtService jwtService = new JwtService("test-secret-that-is-at-least-32-bytes-long!!", 60);
    AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(userRepository, passwordEncoder, jwtService);
    }

    @Test
    void registerNormalizesEmailHashesPasswordAndIssuesToken() {
        UUID id = UUID.randomUUID();
        when(userRepository.existsByEmail("jane@example.com")).thenReturn(false);
        when(userRepository.save(any())).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(id);
            return u;
        });

        AuthResponse r = service.register(new RegisterRequest("  Jane@Example.COM ", "s3cretpass", "  Jane Doe "));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("jane@example.com");
        assertThat(saved.getValue().getFullName()).isEqualTo("Jane Doe");
        assertThat(saved.getValue().getPasswordHash()).isNotEqualTo("s3cretpass");
        assertThat(passwordEncoder.matches("s3cretpass", saved.getValue().getPasswordHash())).isTrue();
        assertThat(jwtService.extractUserId(r.token())).isEqualTo(id);
    }

    @Test
    void registerRejectsDuplicateEmail() {
        when(userRepository.existsByEmail("jane@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.register(new RegisterRequest("jane@example.com", "s3cretpass", "Jane")))
                .isInstanceOf(ConflictException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void loginSucceedsWithCorrectPasswordRegardlessOfEmailCase() {
        User user = User.builder().id(UUID.randomUUID()).email("jane@example.com")
                .passwordHash(passwordEncoder.encode("s3cretpass")).fullName("Jane").build();
        when(userRepository.findByEmail("jane@example.com")).thenReturn(Optional.of(user));

        AuthResponse r = service.login(new LoginRequest("JANE@example.com", "s3cretpass"));

        assertThat(r.userId()).isEqualTo(user.getId());
        assertThat(jwtService.isTokenValid(r.token())).isTrue();
    }

    @Test
    void loginFailsWithSameErrorForWrongPasswordAndUnknownEmail() {
        User user = User.builder().id(UUID.randomUUID()).email("jane@example.com")
                .passwordHash(passwordEncoder.encode("s3cretpass")).build();
        when(userRepository.findByEmail("jane@example.com")).thenReturn(Optional.of(user));
        when(userRepository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(new LoginRequest("jane@example.com", "wrong-password")))
                .isInstanceOf(UnauthorizedException.class).hasMessage("Invalid email or password");
        assertThatThrownBy(() -> service.login(new LoginRequest("nobody@example.com", "whatever")))
                .isInstanceOf(UnauthorizedException.class).hasMessage("Invalid email or password");
    }
}
