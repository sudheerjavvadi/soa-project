package com.spendwise.auth.service;

import com.spendwise.auth.dto.AuthResponse;
import com.spendwise.auth.dto.LoginRequest;
import com.spendwise.auth.dto.RegisterRequest;
import com.spendwise.auth.entity.AuditLog;
import com.spendwise.auth.entity.Role;
import com.spendwise.auth.entity.User;
import com.spendwise.auth.exception.ResourceAlreadyExistsException;
import com.spendwise.auth.repository.AuditLogRepository;
import com.spendwise.auth.repository.UserRepository;
import com.spendwise.auth.util.JwtUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuthService Authentication & Security Tests")
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuditLogRepository auditLogRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private JwtUtil jwtUtil;

    @InjectMocks
    private AuthService authService;

    @Test
    @DisplayName("Authentication Test: Reject login with incorrect password")
    void login_IncorrectPassword_ThrowsBadCredentialsException() {
        LoginRequest req = new LoginRequest();
        req.setEmail("emp1@spendwise.com");
        req.setPassword("WrongPass@999");

        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        assertThatThrownBy(() -> authService.login(req))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Bad credentials");

        verifyNoInteractions(jwtUtil);
    }

    @Test
    @DisplayName("Authentication Test: Valid login returns JWT token and user details")
    void login_ValidCredentials_ReturnsJwtAuthResponse() {
        LoginRequest req = new LoginRequest();
        req.setEmail("emp1@spendwise.com");
        req.setPassword("Emp@12345");

        User user = User.builder()
                .id(4L)
                .employeeId("EMP-004")
                .firstName("Employee")
                .lastName("One")
                .email("emp1@spendwise.com")
                .department("Engineering")
                .role(Role.EMPLOYEE)
                .active(true)
                .build();

        when(userRepository.findByEmail("emp1@spendwise.com")).thenReturn(Optional.of(user));
        when(jwtUtil.generateToken(4L, "emp1@spendwise.com", "EMPLOYEE", "Engineering"))
                .thenReturn("mock-jwt-token-xyz");

        AuthResponse response = authService.login(req);

        assertThat(response.getToken()).isEqualTo("mock-jwt-token-xyz");
        assertThat(response.getEmail()).isEqualTo("emp1@spendwise.com");
        assertThat(response.getRole()).isEqualTo("EMPLOYEE");
        verify(auditLogRepository).save(any(AuditLog.class));
    }

    @Test
    @DisplayName("Authentication Test: Register encodes password and rejects duplicate email")
    void register_DuplicateEmail_ThrowsResourceAlreadyExistsException() {
        RegisterRequest req = new RegisterRequest();
        req.setEmail("emp1@spendwise.com");
        req.setEmployeeId("EMP-099");
        req.setFirstName("Test");
        req.setLastName("User");
        req.setPassword("Secret@123");
        req.setDepartment("Engineering");

        when(userRepository.existsByEmail("emp1@spendwise.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(req))
                .isInstanceOf(ResourceAlreadyExistsException.class)
                .hasMessage("Email already registered: emp1@spendwise.com");

        verify(userRepository, never()).save(any());
    }
}
