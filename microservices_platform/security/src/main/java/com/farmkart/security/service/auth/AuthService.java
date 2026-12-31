package com.farmkart.security.service.auth;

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

/**
 * Account authentication: registration, password and OTP login, password
 * reset, logout and token issuance.
 */
public interface AuthService {

    AuthTokenResponse register(RegisterRequest request);

    OtpSentResponse sendOtp(SendOtpRequest request);

    AuthTokenResponse verifyOtp(VerifyOtpRequest request);

    AuthTokenResponse login(LoginRequest request);

    ForgotPasswordResponse forgotPassword(ForgotPasswordRequest request);

    MessageResponse resetPassword(ResetPasswordRequest request);

    MessageResponse logout(String accessToken, boolean allDevices);

    /** Issues access and refresh tokens for an already-authenticated user. */
    AuthTokenResponse issueTokensForUser(User user);
}
