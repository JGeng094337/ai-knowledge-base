package org.example.aiknowledgebase.service;

import org.example.aiknowledgebase.common.BusinessException;
import org.example.aiknowledgebase.entity.User;
import org.example.aiknowledgebase.mapper.UserMapper;
import org.example.aiknowledgebase.service.impl.UserServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {
    @Mock private UserMapper userMapper;
    @Mock private PasswordEncoder passwordEncoder;
    @InjectMocks private UserServiceImpl service;

    @Test
    void registerStoresOnlyEncodedPassword() {
        User user = new User();
        user.setUsername("alice");
        user.setPassword("plain-password");
        when(userMapper.selectCount(any())).thenReturn(0L);
        when(passwordEncoder.encode("plain-password")).thenReturn("$2a$10$encoded");

        service.register(user);

        assertEquals("$2a$10$encoded", user.getPassword());
        verify(userMapper).insert(user);
    }

    @Test
    void legacyPlaintextPasswordIsUpgradedAfterSuccessfulLogin() {
        User stored = new User();
        stored.setId(1L);
        stored.setUsername("legacy");
        stored.setPassword("old-password");
        when(userMapper.selectOne(any())).thenReturn(stored);
        when(passwordEncoder.encode("old-password")).thenReturn("$2a$10$upgraded");

        User authenticated = service.authenticate("legacy", "old-password");

        assertSame(stored, authenticated);
        assertEquals("$2a$10$upgraded", stored.getPassword());
        verify(userMapper).updateById(stored);
    }

    @Test
    void wrongPasswordReturnsUnauthorized() {
        User stored = new User();
        stored.setPassword("old-password");
        when(userMapper.selectOne(any())).thenReturn(stored);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.authenticate("legacy", "wrong")
        );

        assertEquals(401, exception.getStatus().value());
        verify(userMapper, never()).updateById(any(User.class));
    }
}
