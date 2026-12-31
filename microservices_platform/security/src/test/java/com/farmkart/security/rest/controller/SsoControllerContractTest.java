package com.farmkart.security.rest.controller;

import com.farmkart.common.rest.exception.GlobalExceptionHandler;
import com.farmkart.security.service.sso.SsoService;
import com.farmkart.security.service.sso.SsoServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Pins the stub contract: providers are listed, enterprise login answers 501. */
class SsoControllerContractTest {

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        SsoService ssoService = new SsoServiceImpl("", "");
        mvc = MockMvcBuilders.standaloneSetup(new SsoController(ssoService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void providersListsLiveAndStubbedProviders() throws Exception {
        mvc.perform(get("/api/v1/auth/sso/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[?(@.provider=='GOOGLE')]").exists())
                .andExpect(jsonPath("$.data[?(@.provider=='SAML')].enabled").value(false));
    }

    @Test
    void enterpriseSsoLoginAnswers501UntilItGoesLive() throws Exception {
        mvc.perform(post("/api/v1/auth/sso/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"SAML\",\"samlResponse\":\"base64...\"}"))
                .andExpect(status().isNotImplemented())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void unknownSsoProviderIsA400() throws Exception {
        mvc.perform(post("/api/v1/auth/sso/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"FACEBOOK\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }
}
