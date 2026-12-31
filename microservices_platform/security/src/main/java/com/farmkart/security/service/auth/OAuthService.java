package com.farmkart.security.service.auth;

import com.farmkart.security.client.dto.AuthTokenResponse;
import com.farmkart.security.client.dto.OAuthLoginRequest;

/** Login with an external OAuth provider's token (Google, …). */
public interface OAuthService {

    AuthTokenResponse login(OAuthLoginRequest request);
}
