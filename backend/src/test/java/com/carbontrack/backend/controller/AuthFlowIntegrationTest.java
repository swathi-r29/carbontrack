package com.carbontrack.backend.controller;

import com.carbontrack.backend.service.EmailService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuthFlowIntegrationTest {

    private static final String VERCEL_ORIGIN = "https://carbontrack-navy.vercel.app";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private JavaMailSender javaMailSender;

    @MockBean
    private ClientRegistrationRepository clientRegistrationRepository;

    @MockBean
    private EmailService emailService;

    @Test
    void fullAuthAndCorsFlowWorksEndToEnd() throws Exception {
        // 1. CORS preflight for login must allow Accept-Language, Cache-Control, Authorization, Content-Type
        mockMvc.perform(options("/api/auth/login")
                        .header("Origin", VERCEL_ORIGIN)
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type,accept-language,cache-control,authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", VERCEL_ORIGIN))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"))
                .andExpect(header().string("Access-Control-Allow-Headers", containsString("Accept-Language")))
                .andExpect(header().string("Access-Control-Allow-Headers", containsString("Cache-Control")))
                .andExpect(header().string("Access-Control-Allow-Headers", containsString("Authorization")))
                .andExpect(header().string("Access-Control-Allow-Headers", containsString("Content-Type")));

        String email = "authguard@example.com";
        String username = "authguard_user";
        String password = "Password@123";

        // 2. Register user with language preference
        mockMvc.perform(post("/api/auth/register/user")
                        .header("Origin", VERCEL_ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Auth Guard",
                                "username", username,
                                "email", email,
                                "password", password,
                                "language", "ta"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(header().string("Access-Control-Allow-Origin", VERCEL_ORIGIN))
                .andExpect(jsonPath("$.username").value(username));

        // 3. Login by email with rememberMe=true -> 30-day JWT
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .header("Origin", VERCEL_ORIGIN)
                        .header("Accept-Language", "ta")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password,
                                "rememberMe", true
                        ))))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", VERCEL_ORIGIN))
                .andExpect(jsonPath("$.accessToken").isString())
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String token = loginJson.get("accessToken").asText();
        String[] parts = token.split("\\.");
        byte[] decoded = Base64.getUrlDecoder().decode(parts[1]);
        JsonNode claims = objectMapper.readTree(new String(decoded, StandardCharsets.UTF_8));
        long ttlSeconds = claims.get("exp").asLong() - claims.get("iat").asLong();
        assertTrue(ttlSeconds >= 29L * 24 * 3600, "Remember-me JWT TTL should be ~30 days, got " + ttlSeconds + "s");

        // 4. Login by username works as well
        mockMvc.perform(post("/api/auth/login")
                        .header("Origin", VERCEL_ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", username,
                                "password", password,
                                "rememberMe", false
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString());

        // 5. Authenticated profile request works
        mockMvc.perform(get("/api/users/profile")
                        .header("Origin", VERCEL_ORIGIN)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", VERCEL_ORIGIN))
                .andExpect(jsonPath("$.username").value(username));

        // 6. Language sync endpoint works with Accept-Language header
        mockMvc.perform(put("/api/users/language")
                        .header("Origin", VERCEL_ORIGIN)
                        .header("Authorization", "Bearer " + token)
                        .header("Accept-Language", "ta")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("language", "ta"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.language").value("ta"));

        // 7. Wrong password returns 401 with CORS header intact
        mockMvc.perform(post("/api/auth/login")
                        .header("Origin", VERCEL_ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "WrongPassword@999"
                        ))))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Access-Control-Allow-Origin", VERCEL_ORIGIN));
    }
}
