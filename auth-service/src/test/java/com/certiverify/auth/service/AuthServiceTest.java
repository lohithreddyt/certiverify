package com.certiverify.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.certiverify.auth.dto.AuthResponse;
import com.certiverify.auth.dto.LoginRequest;
import com.certiverify.auth.dto.RegisterRequest;
import com.certiverify.auth.entity.User;
import com.certiverify.auth.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    private AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(userRepository, passwordEncoder, jwtService);
    }

    private static RegisterRequest registerRequest(String email) {
        RegisterRequest request = new RegisterRequest();
        request.setInstitutionName("  ABC University ");
        request.setEmail(email);
        request.setPassword("secret123");
        return request;
    }

    private static LoginRequest loginRequest(String email, String password) {
        LoginRequest request = new LoginRequest();
        request.setEmail(email);
        request.setPassword(password);
        return request;
    }

    private static User user(String role) {
        User user = new User();
        user.setEmail("abc@uni.edu");
        user.setPassword("ENCODED");
        user.setRole(role);
        user.setInstitutionName("ABC University");
        return user;
    }

    // -------------------------------------------------------------- register

    @Test
    @DisplayName("register: stores a BCrypt-encoded password and ALWAYS the INSTITUTION role")
    void register_savesInstitutionWithEncodedPassword() {

        when(userRepository.existsByEmail("abc@uni.edu")).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("ENCODED");

        String message = service.register(registerRequest("  ABC@Uni.EDU "));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());

        assertThat(message).isEqualTo("Registration successful");
        assertThat(saved.getValue().getEmail()).isEqualTo("abc@uni.edu");       // trimmed + lower-cased
        assertThat(saved.getValue().getInstitutionName()).isEqualTo("ABC University");
        assertThat(saved.getValue().getPassword()).isEqualTo("ENCODED").isNotEqualTo("secret123");
        assertThat(saved.getValue().getRole()).isEqualTo("INSTITUTION");
    }

    @Test
    @DisplayName("register: a duplicate email is refused")
    void register_duplicateEmail_isRefused() {

        when(userRepository.existsByEmail("abc@uni.edu")).thenReturn(true);

        assertThatThrownBy(() -> service.register(registerRequest("abc@uni.edu")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Email is already registered");

        verify(userRepository, never()).save(any());
    }

    // ----------------------------------------------------------------- login

    @Test
    @DisplayName("login: correct credentials return a JWT, the email and the role")
    void login_success_returnsToken() {

        when(userRepository.findByEmail("abc@uni.edu")).thenReturn(Optional.of(user("INSTITUTION")));
        when(passwordEncoder.matches("secret123", "ENCODED")).thenReturn(true);
        when(jwtService.generateToken("abc@uni.edu", "INSTITUTION")).thenReturn("JWT-TOKEN");

        AuthResponse response = service.login(loginRequest(" ABC@uni.edu ", "secret123"));

        assertThat(response.getToken()).isEqualTo("JWT-TOKEN");
        assertThat(response.getEmail()).isEqualTo("abc@uni.edu");
        assertThat(response.getRole()).isEqualTo("INSTITUTION");
    }

    @Test
    @DisplayName("login: wrong password and unknown email give the SAME message (no user enumeration)")
    void login_failures_doNotRevealWhichPartWasWrong() {

        when(userRepository.findByEmail("abc@uni.edu")).thenReturn(Optional.of(user("INSTITUTION")));
        when(passwordEncoder.matches("wrong", "ENCODED")).thenReturn(false);
        when(userRepository.findByEmail("ghost@uni.edu")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(loginRequest("abc@uni.edu", "wrong")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid email or password");

        assertThatThrownBy(() -> service.login(loginRequest("ghost@uni.edu", "whatever")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid email or password");

        verify(jwtService, never()).generateToken(any(), any());
    }
}
