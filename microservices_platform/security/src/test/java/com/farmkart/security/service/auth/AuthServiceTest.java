package com.farmkart.security.service.auth;

import com.farmkart.client.enums.UserRole;
import com.farmkart.contracts.events.FkTopics;
import com.farmkart.contracts.events.UserRegisteredEvent;
import com.farmkart.repository.RefreshTokenRepository;
import com.farmkart.repository.UserRepository;
import com.farmkart.repository.entity.RefreshToken;
import com.farmkart.repository.entity.User;
import com.farmkart.security.client.dto.AuthTokenResponse;
import com.farmkart.security.client.dto.ForgotPasswordRequest;
import com.farmkart.security.client.dto.ForgotPasswordResponse;
import com.farmkart.security.client.dto.LoginRequest;
import com.farmkart.security.client.dto.MessageResponse;
import com.farmkart.security.client.dto.RegisterRequest;
import com.farmkart.security.client.dto.ResetPasswordRequest;
import com.farmkart.security.client.dto.VerifyOtpRequest;
import com.farmkart.security.service.jwt.JwtUtil;
import com.farmkart.starter.common.events.DomainEventPublisher;
import com.farmkart.starter.common.exception.BusinessException;
import com.farmkart.starter.common.security.FkTokenRevocationService;
import com.farmkart.starter.common.sms.SmsGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The platform's most security-sensitive business logic: registration, login,
 * token issuance/rotation, password reset and logout (ADR-0010 / Phase 10).
 */
class AuthServiceTest {

    private UserRepository userRepository;
    private RefreshTokenRepository refreshTokenRepository;
    private PasswordEncoder passwordEncoder;
    private JwtUtil jwtUtil;
    private OtpService otpService;
    private SmsGateway smsGateway;
    private DomainEventPublisher eventPublisher;
    private FkTokenRevocationService tokenRevocation;

    private AuthService authService;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        userRepository = mock(UserRepository.class);
        refreshTokenRepository = mock(RefreshTokenRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        jwtUtil = mock(JwtUtil.class);
        otpService = mock(OtpService.class);
        smsGateway = mock(SmsGateway.class);
        eventPublisher = mock(DomainEventPublisher.class);
        tokenRevocation = mock(FkTokenRevocationService.class);

        ObjectProvider<FkTokenRevocationService> revocationProvider = mock(ObjectProvider.class);
        when(revocationProvider.getIfAvailable(any())).thenReturn(tokenRevocation);

        authService = new AuthServiceImpl(userRepository, refreshTokenRepository, passwordEncoder,
                jwtUtil, otpService, smsGateway, eventPublisher, revocationProvider);
    }

    // ── register ────────────────────────────────────────────────────────────

    @Test
    void registerRejectsDuplicateEmailWithoutSavingAnything() {
        when(userRepository.existsByEmail("raj@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(register("raj@example.com", "9876543210")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Email already registered");
        verify(userRepository, never()).save(any());
        verifyNoInteractions(eventPublisher, smsGateway);
    }

    @Test
    void registerHashesPasswordLowercasesEmailPublishesEventAndSendsOtp() {
        when(passwordEncoder.encode("SecurePass123")).thenReturn("$2a$hash");
        when(otpService.generateAndStore("9876543210")).thenReturn("123456");

        AuthTokenResponse response = authService.register(register("Raj@Example.COM", "9876543210"));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("raj@example.com");
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("$2a$hash");

        // the chosen account type sticks; nobody is silently labelled a legacy role
        assertThat(saved.getValue().getRole()).isEqualTo(UserRole.FARMER);

        verify(eventPublisher).publish(eq(FkTopics.USER_REGISTERED), anyString(), any(UserRegisteredEvent.class));
        verify(smsGateway).sendOtp("9876543210", "123456");

        // registration never hands out tokens before OTP verification
        assertThat(response.accessToken()).isNull();
        assertThat(response.refreshToken()).isNull();
        assertThat(response.otpSent()).isTrue();
    }

    // ── login ───────────────────────────────────────────────────────────────

    @Test
    void loginGivesTheSameErrorForUnknownUserAndWrongPassword() {
        when(userRepository.findByEmail("ghost@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByMobile("ghost@example.com")).thenReturn(Optional.empty());

        User user = user(7L, "raj@example.com", "9876543210");
        user.setPasswordHash("$2a$hash");
        when(userRepository.findByEmail("raj@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "$2a$hash")).thenReturn(false);

        String unknownUserMessage = exceptionMessage(() ->
                authService.login(new LoginRequest("ghost@example.com", "whatever")));
        String wrongPasswordMessage = exceptionMessage(() ->
                authService.login(new LoginRequest("raj@example.com", "wrong")));

        // identical messages: login must not reveal whether the account exists
        assertThat(unknownUserMessage).isEqualTo(wrongPasswordMessage);
    }

    @Test
    void loginRotatesTheRefreshTokenAndStoresOnlyItsHash() {
        User user = user(7L, "raj@example.com", "9876543210");
        user.setPasswordHash("$2a$hash");
        when(userRepository.findByEmail("raj@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("SecurePass123", "$2a$hash")).thenReturn(true);
        when(jwtUtil.generateAccessToken(anyLong(), anyString())).thenReturn("access-jwt");
        when(jwtUtil.generateRefreshTokenValue()).thenReturn("raw-refresh-value");
        when(jwtUtil.refreshTokenExpiry()).thenReturn(Instant.now().plusSeconds(3600));

        AuthTokenResponse response =
                authService.login(new LoginRequest("raj@example.com", "SecurePass123"));

        assertThat(response.accessToken()).isEqualTo("access-jwt");
        assertThat(response.refreshToken()).isEqualTo("raw-refresh-value");

        verify(refreshTokenRepository).deleteByUserId(7L);
        ArgumentCaptor<RefreshToken> stored = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(stored.capture());
        // only a SHA-256 hex digest is persisted, never the raw token
        assertThat(stored.getValue().getTokenHash())
                .isNotEqualTo("raw-refresh-value")
                .hasSize(64)
                .matches("[0-9a-f]+");
    }

    // ── OTP login ───────────────────────────────────────────────────────────

    @Test
    void verifyOtpRejectsInvalidCode() {
        when(otpService.verify("9876543210", "000000")).thenReturn(false);

        assertThatThrownBy(() -> authService.verifyOtp(new VerifyOtpRequest("9876543210", "000000", null)))
                .isInstanceOf(BusinessException.class);
        verifyNoInteractions(jwtUtil);
    }

    @Test
    void verifyOtpCreatesAMobileFirstUserWhenNoneExists() {
        when(otpService.verify("9876543210", "123456")).thenReturn(true);
        when(userRepository.findByMobile("9876543210")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) {
                u.setId(42L);
            }
            return u;
        });
        when(jwtUtil.generateAccessToken(anyLong(), anyString())).thenReturn("access-jwt");
        when(jwtUtil.generateRefreshTokenValue()).thenReturn("raw-refresh-value");
        when(jwtUtil.refreshTokenExpiry()).thenReturn(Instant.now().plusSeconds(3600));

        AuthTokenResponse response = authService.verifyOtp(
                new VerifyOtpRequest("9876543210", "123456", UserRole.YARD_OWNER));

        assertThat(response.userId()).isEqualTo(42L);
        assertThat(response.accessToken()).isEqualTo("access-jwt");
        // the caller picked an account type for the brand-new number
        assertThat(response.role()).isEqualTo(UserRole.YARD_OWNER);
    }

    @Test
    void verifyOtpNeverGrantsAdminRolesAndDefaultsNewUsersToBuyer() {
        when(otpService.verify("9876543210", "123456")).thenReturn(true);
        when(userRepository.findByMobile("9876543210")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) {
                u.setId(42L);
            }
            return u;
        });
        when(jwtUtil.generateAccessToken(anyLong(), anyString())).thenReturn("access-jwt");
        when(jwtUtil.generateRefreshTokenValue()).thenReturn("raw-refresh-value");
        when(jwtUtil.refreshTokenExpiry()).thenReturn(Instant.now().plusSeconds(3600));

        AuthTokenResponse response = authService.verifyOtp(
                new VerifyOtpRequest("9876543210", "123456", UserRole.MASTER_ADMIN));

        // privilege escalation via signup payload is impossible: falls back to BUYER
        assertThat(response.role()).isEqualTo(UserRole.BUYER);
    }

    @Test
    void verifyOtpKeepsTheSavedRoleOfAnExistingAccountWhateverTheRequestClaims() {
        User existing = user(7L, "raj@example.com", "9876543210");
        existing.setRole(UserRole.FARMER);
        when(otpService.verify("9876543210", "123456")).thenReturn(true);
        when(userRepository.findByMobile("9876543210")).thenReturn(Optional.of(existing));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jwtUtil.generateAccessToken(anyLong(), anyString())).thenReturn("access-jwt");
        when(jwtUtil.generateRefreshTokenValue()).thenReturn("raw-refresh-value");
        when(jwtUtil.refreshTokenExpiry()).thenReturn(Instant.now().plusSeconds(3600));

        AuthTokenResponse response = authService.verifyOtp(
                new VerifyOtpRequest("9876543210", "123456", UserRole.WAREHOUSE_OWNER));

        assertThat(response.role()).isEqualTo(UserRole.FARMER);
    }

    // ── password reset ──────────────────────────────────────────────────────

    @Test
    void forgotPasswordNeverRevealsWhetherTheAccountExists() {
        when(userRepository.findByEmail("ghost@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByMobile("ghost@example.com")).thenReturn(Optional.empty());

        ForgotPasswordResponse response = authService.forgotPassword(
                new ForgotPasswordRequest("ghost@example.com"));

        assertThat(response.sent()).isTrue();
        verifyNoInteractions(otpService, smsGateway);
    }

    @Test
    void resetPasswordKillsEverySessionOfTheUser() {
        User user = user(7L, "raj@example.com", "9876543210");
        when(userRepository.findByEmail("raj@example.com")).thenReturn(Optional.of(user));
        when(otpService.verify("reset:9876543210", "123456")).thenReturn(true);
        when(passwordEncoder.encode("NewPass12345")).thenReturn("$2a$new");

        MessageResponse response = authService.resetPassword(
                new ResetPasswordRequest("raj@example.com", "123456", "NewPass12345"));

        assertThat(response.message()).contains("updated");
        assertThat(user.getPasswordHash()).isEqualTo("$2a$new");
        verify(refreshTokenRepository).deleteByUserId(7L);
        verify(tokenRevocation).revokeAllForUser(7L);
    }

    @Test
    void resetPasswordWithWrongOtpChangesNothing() {
        User user = user(7L, "raj@example.com", "9876543210");
        user.setPasswordHash("$2a$old");
        when(userRepository.findByEmail("raj@example.com")).thenReturn(Optional.of(user));
        when(otpService.verify("reset:9876543210", "000000")).thenReturn(false);

        assertThatThrownBy(() -> authService.resetPassword(
                new ResetPasswordRequest("raj@example.com", "000000", "NewPass12345")))
                .isInstanceOf(BusinessException.class);
        assertThat(user.getPasswordHash()).isEqualTo("$2a$old");
        verifyNoInteractions(tokenRevocation);
    }

    // ── logout ──────────────────────────────────────────────────────────────

    @Test
    void logoutIsIdempotentForGarbageTokens() {
        when(jwtUtil.parse("garbage")).thenThrow(new IllegalArgumentException("bad token"));

        MessageResponse response = authService.logout("garbage", false);

        assertThat(response.message()).isEqualTo("Logged out");
        verifyNoInteractions(tokenRevocation, refreshTokenRepository);
    }

    // ── helpers ─────────────────────────────────────────────────────────────

    private static RegisterRequest register(String email, String mobile) {
        return new RegisterRequest("Raj Kumar", email, mobile, UserRole.FARMER, "SecurePass123");
    }

    private static User user(Long id, String email, String mobile) {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        user.setMobile(mobile);
        user.setRole(UserRole.BUYER);
        return user;
    }

    private static String exceptionMessage(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        try {
            call.call();
            throw new AssertionError("expected a BusinessException");
        } catch (BusinessException e) {
            return e.getMessage();
        } catch (Throwable t) {
            throw new AssertionError("expected a BusinessException", t);
        }
    }
}
