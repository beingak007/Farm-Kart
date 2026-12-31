package com.farmkart.security.service.sso;

import com.farmkart.starter.common.aop.FkAudit;
import com.farmkart.security.client.dto.AuthTokenResponse;
import com.farmkart.security.client.dto.SsoLoginRequest;
import com.farmkart.security.client.dto.SsoProviderResponse;
import com.farmkart.starter.common.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Enterprise SSO (SAML / OIDC) — STUB.
 *
 * <p>The social OAuth providers (Google, Microsoft) are live and handled by
 * {@code OAuthService}. This service reserves the API surface for enterprise
 * identity providers: it advertises the providers and rejects login attempts
 * with 501 until a real SAML/OIDC integration lands. The contract (DTOs and
 * endpoints) is fixed now so frontend and gateway wiring do not change when
 * the implementation arrives.</p>
 */
@Service
public class SsoServiceImpl implements SsoService {

    private static final Set<String> STUBBED_PROVIDERS = Set.of("SAML", "OIDC");

    private final boolean googleEnabled;
    private final boolean microsoftEnabled;

    public SsoServiceImpl(
            @Value("${farmkart.oauth.google-client-id:}") String googleClientId,
            @Value("${farmkart.oauth.microsoft-client-id:}") String microsoftClientId) {
        this.googleEnabled = googleClientId != null && !googleClientId.isBlank();
        this.microsoftEnabled = microsoftClientId != null && !microsoftClientId.isBlank();
    }

    /** All sign-in providers the platform offers, live and stubbed. */
    public List<SsoProviderResponse> providers() {
        return List.of(
                new SsoProviderResponse("GOOGLE", "Google", googleEnabled, "/api/v1/auth/oauth/login"),
                new SsoProviderResponse("MICROSOFT", "Microsoft", microsoftEnabled, "/api/v1/auth/oauth/login"),
                new SsoProviderResponse("SAML", "Enterprise SSO (SAML)", false, "/api/v1/auth/sso/login"),
                new SsoProviderResponse("OIDC", "Enterprise SSO (OIDC)", false, "/api/v1/auth/sso/login"));
    }

    /** Stub: always 501 until a real identity-provider integration is wired in. */
    @FkAudit(action = "SSO_LOGIN")
    public AuthTokenResponse login(SsoLoginRequest request) {
        String provider = request.provider() == null
                ? "" : request.provider().trim().toUpperCase(Locale.ROOT);
        if (!STUBBED_PROVIDERS.contains(provider)) {
            throw new BusinessException(400,
                    "Unknown SSO provider. For Google or Microsoft use POST /api/v1/auth/oauth/login.");
        }
        throw new BusinessException(501,
                "Enterprise SSO (" + provider + ") is not enabled yet. Use mobile OTP, password, or Google/Microsoft login.");
    }
}
