package com.cms.media.service;

import com.cms.media.dto.RegisterRequest;
import com.cms.media.entity.User;
import com.cms.media.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.dao.DataIntegrityViolationException;
import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserServiceTest {
    UserRepository repository = mock(UserRepository.class);
    BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    UserService service = new UserService(repository, encoder);

    @Test
    void storesPasswordHashAndUserRole() {
        service.register(new RegisterRequest("reader", "password123"));
        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(repository).save(saved.capture());
        assertEquals("reader", saved.getValue().getUsername());
        assertEquals("USER", saved.getValue().getRole());
        assertNotEquals("password123", saved.getValue().getPassword());
        assertTrue(encoder.matches("password123", saved.getValue().getPassword()));
    }

    @Test
    void concurrentRegistrationReturnsConflict() {
        when(repository.save(any())).thenThrow(new DataIntegrityViolationException("duplicate"));
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.register(new RegisterRequest("reader", "password123")));
        assertEquals(409, error.getStatusCode().value());
    }
}
