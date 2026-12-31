package com.farmkart.security.service.auth;

import com.farmkart.starter.common.aop.FkAudit;
import com.farmkart.client.enums.AuthProvider;
import com.farmkart.client.enums.UserRole;
import com.farmkart.contracts.events.FkBaseEvent;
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
import com.farmkart.security.client.dto.OtpSentResponse;
import com.farmkart.security.client.dto.RegisterRequest;
import com.farmkart.security.client.dto.ResetPasswordRequest;
import com.farmkart.security.client.dto.SendOtpRequest;
import com.farmkart.security.client.dto.VerifyOtpRequest;
import com.farmkart.security.constants.SecurityServiceConstants;
import com.farmkart.security.service.jwt.JwtUtil;
import com.farmkart.starter.common.events.DomainEventPublisher;
import com.farmkart.starter.common.exception.BusinessException;
import com.farmkart.starter.common.security.FkJwtClaims;
import com.farmkart.starter.common.security.FkTokenRevocationService;
import com.farmkart.starter.common.sms.SmsGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;

@Service
public class AuthServiceImpl implements AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthServiceImpl.class);
    private static final String RESET_OTP_PREFIX = "reset:";

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final OtpService otpService;
    private final SmsGateway smsGateway;
    private final DomainEventPublisher eventPublisher;
    private final FkTokenRevocationService tokenRevocation;

    public AuthServiceImpl(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtUtil jwtUtil,
            OtpService otpService,
            SmsGateway smsGateway,
            DomainEventPublisher eventPublisher,
            ObjectProvider<FkTokenRevocationService> tokenRevocationProvider) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.otpService = otpService;
        this.smsGateway = smsGateway;
        this.eventPublisher = eventPublisher;
        this.tokenRevocation = tokenRevocationProvider.getIfAvailable(() -> FkTokenRevocationService.NOOP);
    }

    @Transactional
    @FkAudit(action = "USER_REGISTER")
    public AuthTokenResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            throw new BusinessException("Email already registered");
        }
        if (userRepository.existsByMobile(request.mobile())) {
            throw new BusinessException("Mobile already registered");
        }

        User user = new User();
        user.setName(request.name());
        user.setEmail(request.email().toLowerCase());
        user.setMobile(request.mobile());
        user.setRole(UserRole.forSignup(request.role()));
        user.setAuthProvider(AuthProvider.LOCAL);
        if (request.password() != null && !request.password().isBlank()) {
            user.setPasswordHash(passwordEncoder.encode(request.password()));
        }
        user.setEmailVerified(false);
        user.setMobileVerified(false);
        userRepository.save(user);

        UserRegisteredEvent event = new UserRegisteredEvent(
                new FkBaseEvent(FkTopics.USER_REGISTERED, SecurityServiceConstants.SERVICE_ORIGIN),
                user.getId(), user.getEmail(), user.getMobile(),
                user.getRole().name(), Instant.now());
        eventPublisher.publish(FkTopics.USER_REGISTERED, String.valueOf(user.getId()), event);

        String otp = otpService.generateAndStore(user.getMobile());
        dispatchOtp(user.getMobile(), otp);

        return new AuthTokenResponse(null, null, user.getId(), user.getRole(), true);
    }

    public OtpSentResponse sendOtp(SendOtpRequest request) {
        String otp = otpService.generateAndStore(request.mobile());
        dispatchOtp(request.mobile(), otp);
        return new OtpSentResponse(true);
    }

    private void dispatchOtp(String mobile, String otp) {
        smsGateway.sendOtp(mobile, otp);
    }

    @Transactional
    @FkAudit(action = "OTP_LOGIN")
    public AuthTokenResponse verifyOtp(VerifyOtpRequest request) {
        if (!otpService.verify(request.mobile(), request.otp())) {
            throw new BusinessException("Invalid or expired OTP");
        }

        User user = userRepository.findByMobile(request.mobile())
                .orElseGet(() -> createMobileUser(request.mobile(), request.role()));

        user.setMobileVerified(true);
        userRepository.save(user);
        return issueTokens(user);
    }

    private User createMobileUser(String mobile, UserRole requestedRole) {
        User user = new User();
        user.setAuthProvider(AuthProvider.MOBILE);
        user.setName("User " + mobile.substring(Math.max(0, mobile.length() - 4)));
        user.setEmail(mobile + "@mobile.farmkart.local");
        user.setMobile(mobile);
        user.setRole(UserRole.forSignup(requestedRole));
        user.setEmailVerified(false);
        user.setMobileVerified(true);
        return userRepository.save(user);
    }

    @Transactional
    @FkAudit(action = "USER_LOGIN")
    public AuthTokenResponse login(LoginRequest request) {
        User user = findByUsername(request.username())
                .orElseThrow(() -> new BusinessException(401, "Invalid username or password"));

        if (user.getPasswordHash() == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BusinessException(401, "Invalid username or password");
        }

        return issueTokens(user);
    }

    public ForgotPasswordResponse forgotPassword(ForgotPasswordRequest request) {
        findByUsername(request.username()).ifPresent(user -> {
            String otp = otpService.generateAndStore(resetOtpKey(user));
            if (user.getMobile() != null && !user.getMobile().isBlank()) {
                smsGateway.sendOtp(user.getMobile(), otp);
            } else {
                // Never log the OTP itself: logs are not a secure channel (ADR-0010).
                log.warn("Password reset OTP generated for {} but no mobile on file; OTP cannot be delivered",
                        request.username());
            }
        });
        return new ForgotPasswordResponse(
                true, "If an account exists, a reset code has been sent to your registered mobile.");
    }

    @Transactional
    @FkAudit(action = "PASSWORD_RESET")
    public MessageResponse resetPassword(ResetPasswordRequest request) {
        User user = findByUsername(request.username())
                .orElseThrow(() -> new BusinessException("Invalid reset request"));

        if (!otpService.verify(resetOtpKey(user), request.otp())) {
            throw new BusinessException("Invalid or expired reset code");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        // a reset means the old credentials may be compromised: kill every live session
        refreshTokenRepository.deleteByUserId(user.getId());
        tokenRevocation.revokeAllForUser(user.getId());
        return new MessageResponse("Password updated successfully. You can sign in now.");
    }

    private Optional<User> findByUsername(String username) {
        if (username == null || username.isBlank()) {
            return Optional.empty();
        }
        String trimmed = username.trim();
        Optional<User> byEmail = userRepository.findByEmail(trimmed.toLowerCase());
        if (byEmail.isPresent()) {
            return byEmail;
        }
        return userRepository.findByMobile(trimmed);
    }

    private String resetOtpKey(User user) {
        String key = user.getMobile() != null ? user.getMobile() : user.getEmail();
        return RESET_OTP_PREFIX + key;
    }

    /**
     * Logs out the caller. Always succeeds (idempotent): an expired or malformed token has
     * nothing left to revoke.
     *
     * @param allDevices also revoke every other access token of the user and delete all refresh tokens
     */
    @Transactional
    @FkAudit(action = "USER_LOGOUT")
    public MessageResponse logout(String accessToken, boolean allDevices) {
        if (accessToken != null && !accessToken.isBlank()) {
            try {
                FkJwtClaims claims = jwtUtil.parse(accessToken);
                if (allDevices) {
                    tokenRevocation.revokeAllForUser(claims.userId());
                } else {
                    tokenRevocation.revokeToken(claims.jti(), claims.expiresAt());
                }
                // one refresh token per user today, so logging out ends the refresh chain too
                refreshTokenRepository.deleteByUserId(claims.userId());
            } catch (RuntimeException e) {
                log.debug("Logout with unusable token ignored: {}", e.getMessage());
            }
        }
        return new MessageResponse("Logged out");
    }

    public AuthTokenResponse issueTokensForUser(User user) {
        return issueTokens(user);
    }

    private AuthTokenResponse issueTokens(User user) {
        String accessToken = jwtUtil.generateAccessToken(user.getId(), user.getRole().toFkRole().name());
        String refreshTokenValue = jwtUtil.generateRefreshTokenValue();

        refreshTokenRepository.deleteByUserId(user.getId());

        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setUserId(user.getId());
        refreshToken.setTokenHash(hashToken(refreshTokenValue));
        refreshToken.setExpiresAt(jwtUtil.refreshTokenExpiry());
        refreshTokenRepository.save(refreshToken);

        return new AuthTokenResponse(accessToken, refreshTokenValue, user.getId(), user.getRole(), false);
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
