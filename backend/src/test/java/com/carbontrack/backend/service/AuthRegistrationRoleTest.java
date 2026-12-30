package com.carbontrack.backend.service;

import com.carbontrack.backend.dto.LoginRequest;
import com.carbontrack.backend.dto.RegisterRequest;
import com.carbontrack.backend.entity.Organisation;
import com.carbontrack.backend.entity.User;
import com.carbontrack.backend.repository.OrganisationRepository;
import com.carbontrack.backend.repository.PasswordResetTokenRepository;
import com.carbontrack.backend.repository.UserRepository;
import com.carbontrack.backend.security.JwtUtil;
import com.carbontrack.backend.service.impl.AuthServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Date;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthRegistrationRoleTest {
    @Test
    void registrationAlwaysPersistsUserRoleAndSelectedOrganisation() {
        UserRepository users = mock(UserRepository.class);
        OrganisationRepository organisations = mock(OrganisationRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        JwtUtil jwt = mock(JwtUtil.class);
        Organisation organisation = new Organisation();
        organisation.setId(9L);
        organisation.setName("Acme");
        organisation.setActive(true);
        when(users.findByEmail(any())).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase(any())).thenReturn(Optional.empty());
        when(users.findByUsername(any())).thenReturn(Optional.empty());
        when(organisations.findById(9L)).thenReturn(Optional.of(organisation));
        when(encoder.encode(any())).thenReturn("hash");
        when(users.save(any())).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(42L);
            return user;
        });
        when(jwt.generateToken(any(User.class))).thenReturn("token");

        AuthServiceImpl service = new AuthServiceImpl(
                users, organisations, encoder, jwt, mock(AuthenticationManager.class),
                mock(PasswordResetTokenRepository.class), mock(EmailService.class),
                mock(com.carbontrack.backend.service.GoogleOAuth2Service.class));
        RegisterRequest request = new RegisterRequest();
        request.setFullName("Employee One");
        request.setUsername("employee");
        request.setEmail("Employee@Example.Test");
        request.setPassword("Strong!123");

        var response = service.register(request);
        assertEquals("USER", response.getRole());
        assertNull(response.getOrganisationId());
        verify(users).save(argThat(user -> "USER".equals(user.getRole())
                && "employee@example.test".equals(user.getEmail())
                && user.getOrganisation() == null));
    }

    @Test
    void loginWithRememberMeUsesExtendedJwtExpiration() {
        UserRepository users = mock(UserRepository.class);
        OrganisationRepository organisations = mock(OrganisationRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        JwtUtil jwt = new JwtUtil();
        ReflectionTestUtils.setField(jwt, "secret", "testSecretKeyMustBeAtLeast256BitsLongForHMACSHA256SigningTest");
        ReflectionTestUtils.setField(jwt, "expiration", 604800000L);
        ReflectionTestUtils.setField(jwt, "rememberExpiration", 2592000000L);

        User user = new User();
        user.setId(7L);
        user.setUsername("mouli");
        user.setEmail("mouli@example.com");
        user.setRole("USER");
        user.setStatus("ACTIVE");

        when(users.findByEmailIgnoreCaseOrUsernameIgnoreCase("mouli@example.com", "mouli@example.com"))
                .thenReturn(Optional.of(user));

        AuthServiceImpl service = new AuthServiceImpl(
                users, organisations, encoder, jwt, mock(AuthenticationManager.class),
                mock(PasswordResetTokenRepository.class), mock(EmailService.class),
                mock(com.carbontrack.backend.service.GoogleOAuth2Service.class));

        LoginRequest standardReq = new LoginRequest();
        standardReq.setEmail("mouli@example.com");
        standardReq.setPassword("Password@123");
        standardReq.setRememberMe(false);
        String standardToken = service.login(standardReq).getAccessToken();

        LoginRequest rememberReq = new LoginRequest();
        rememberReq.setEmail("mouli@example.com");
        rememberReq.setPassword("Password@123");
        rememberReq.setRememberMe(true);
        String rememberToken = service.login(rememberReq).getAccessToken();

        Date stdExp = jwt.extractExpiration(standardToken);
        Date remExp = jwt.extractExpiration(rememberToken);
        assertTrue(remExp.getTime() - stdExp.getTime() > 20L * 24 * 60 * 60 * 1000);
        assertTrue(jwt.isTokenValid(rememberToken, "Mouli@Example.com"));
    }
}
