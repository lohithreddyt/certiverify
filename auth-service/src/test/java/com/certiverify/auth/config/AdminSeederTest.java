package com.certiverify.auth.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.certiverify.auth.entity.User;
import com.certiverify.auth.repository.UserRepository;

class AdminSeederTest {

    private UserRepository repository;
    private PasswordEncoder encoder;

    @BeforeEach
    void setUp() {
        repository = mock(UserRepository.class);
        encoder = mock(PasswordEncoder.class);
        when(encoder.encode("pw")).thenReturn("ENCODED");
    }

    @Test
    @DisplayName("creates the ADMIN account when email and password are configured")
    void createsAdmin() {

        when(repository.existsByEmail("admin@x.io")).thenReturn(false);

        new AdminSeeder(repository, encoder, " Admin@X.io ", "pw").run();

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo("ADMIN");
        assertThat(saved.getValue().getEmail()).isEqualTo("admin@x.io");
        assertThat(saved.getValue().getPassword()).isEqualTo("ENCODED");
    }

    @Test
    @DisplayName("creates nothing when the credentials are not configured")
    void skipsWhenNotConfigured() {

        new AdminSeeder(repository, encoder, "", "").run();
        new AdminSeeder(repository, encoder, "admin@x.io", " ").run();

        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("does not create a second admin on restart")
    void skipsWhenAdminAlreadyExists() {

        when(repository.existsByEmail("admin@x.io")).thenReturn(true);

        new AdminSeeder(repository, encoder, "admin@x.io", "pw").run();

        verify(repository, never()).save(any());
    }
}
