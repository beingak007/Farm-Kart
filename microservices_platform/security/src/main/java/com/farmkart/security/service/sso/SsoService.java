package com.farmkart.security.service.sso;

import com.farmkart.security.client.dto.AuthTokenResponse;
import com.farmkart.security.client.dto.SsoLoginRequest;
import com.farmkart.security.client.dto.SsoProviderResponse;

import java.util.List;

/** Single sign-on: available providers and provider-token login. */
public interface SsoService {

    List<SsoProviderResponse> providers();

    AuthTokenResponse login(SsoLoginRequest request);
}
