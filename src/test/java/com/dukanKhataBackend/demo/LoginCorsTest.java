package com.dukanKhataBackend.demo;

import com.dukanKhataBackend.demo.config.SecurityConfig;
import com.dukanKhataBackend.demo.modules.auth.controller.AuthController;
import com.dukanKhataBackend.demo.modules.auth.dto.response.LoginResponse;
import com.dukanKhataBackend.demo.modules.auth.service.AuthService;
import com.dukanKhataBackend.demo.modules.auth.service.SessionAuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
class LoginCorsTest {

    private static final String ORIGIN_URL = "http://localhost:3000";
    private static final String LOGIN = "/api/v1/auth/login";
    private static final String CSRF = "/api/v1/auth/csrf";
    private static final String LOGIN_BODY = """
            {"email":"owner@example.test","password":"test-password"}
            """;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockitoBean AuthService authService;
    @MockitoBean SessionAuthService sessionAuthService;

    @Test
    void allowsCredentialedLoginPreflightFromConfiguredOrigin() throws Exception {
        mvc.perform(options(LOGIN)
                        .header(ORIGIN, ORIGIN_URL)
                        .header(ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(ACCESS_CONTROL_REQUEST_HEADERS, "content-type,x-csrf-token"))
                .andExpect(status().isOk())
                .andExpect(header().string(ACCESS_CONTROL_ALLOW_ORIGIN, ORIGIN_URL))
                .andExpect(header().string(ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    @Test
    void blocksPreflightFromAnUnconfiguredOrigin() throws Exception {
        mvc.perform(options(LOGIN)
                        .header(ORIGIN, "https://other.example.test")
                        .header(ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void crossOriginLoginStillRequiresTheCsrfTokenFromItsSession() throws Exception {
        var csrf = mvc.perform(get(CSRF).header(ORIGIN, ORIGIN_URL))
                .andExpect(status().isOk())
                .andExpect(header().string(ACCESS_CONTROL_ALLOW_ORIGIN, ORIGIN_URL))
                .andReturn();
        var session = (MockHttpSession) csrf.getRequest().getSession(false);
        var token = json.readTree(csrf.getResponse().getContentAsString()).path("data");

        mvc.perform(post(LOGIN).header(ORIGIN, ORIGIN_URL)
                        .session(session).contentType(APPLICATION_JSON).content(LOGIN_BODY))
                .andExpect(status().isForbidden());
        verifyNoInteractions(sessionAuthService);

        when(sessionAuthService.login(any(), any(), any())).thenReturn(LoginResponse.builder().build());
        mvc.perform(post(LOGIN).header(ORIGIN, ORIGIN_URL)
                        .session(session).contentType(APPLICATION_JSON).content(LOGIN_BODY)
                        .header(token.path("headerName").asText(), token.path("token").asText()))
                .andExpect(status().isOk())
                .andExpect(header().string(ACCESS_CONTROL_ALLOW_ORIGIN, ORIGIN_URL));

        mvc.perform(get("/api/v1/users/me").header(ORIGIN, ORIGIN_URL).session(session))
                .andExpect(status().isUnauthorized());
    }
}
