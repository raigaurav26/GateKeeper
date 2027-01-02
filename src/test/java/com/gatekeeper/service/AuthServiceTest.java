package com.gatekeeper.service;

import com.gatekeeper.config.JwtUtil;
import com.gatekeeper.exception.InvalidCredentialsException;
import com.gatekeeper.model.Admin;
import com.gatekeeper.repository.AdminRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class AuthServiceTest {

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final JwtUtil jwtUtil = new JwtUtil("test-secret-test-secret-test-secret-123", 60_000);
    private AdminRepository repository;
    private AuthService service;

    @BeforeEach
    void setUp() {
        repository = mock(AdminRepository.class);
        Admin admin = new Admin();
        admin.setUsername("admin");
        admin.setPassword(encoder.encode("s3cret"));
        admin.setRole("ADMIN");
        when(repository.findByUsername(anyString())).thenReturn(Optional.empty());
        when(repository.findByUsername("admin")).thenReturn(Optional.of(admin));
        service = new AuthService(repository, encoder, jwtUtil);
    }

    @Test
    void correctPasswordReturnsAValidToken() {
        Map<String, String> res = service.login("admin", "s3cret");

        assertThat(res).containsEntry("username", "admin").containsEntry("role", "ADMIN");
        assertThat(jwtUtil.validateToken(res.get("token"))).isTrue();
        assertThat(jwtUtil.extractUsername(res.get("token"))).isEqualTo("admin");
    }

    @Test
    void usernameIsTrimmed() {
        assertThat(service.login("  admin ", "s3cret")).containsKey("token");
    }

    @Test
    void wrongPasswordAndUnknownUserFailTheSameWay() {
        assertThatThrownBy(() -> service.login("admin", "wrong"))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid username or password");
        assertThatThrownBy(() -> service.login("nobody", "s3cret"))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid username or password");
    }

    @Test
    void missingFieldsAreABadRequestNotAnNpe() {
        assertThatThrownBy(() -> service.login(null, "s3cret")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.login("  ", "s3cret")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.login("admin", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.login("admin", "")).isInstanceOf(IllegalArgumentException.class);
        verify(repository, never()).findByUsername(null);
    }

    @Test
    void initSeedsDefaultAdminOnlyWhenMissing() {
        service.init();
        verify(repository, never()).save(any());

        when(repository.findByUsername("admin")).thenReturn(Optional.empty());
        service.init();
        verify(repository).save(argThat(a -> a.getUsername().equals("admin")
                && encoder.matches("admin123", a.getPassword())));
    }
}
