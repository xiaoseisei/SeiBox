package com.seibox.seibox.auth;

import com.seibox.seibox.auth.dto.LoginRequest;
import com.seibox.seibox.auth.dto.RegisterRequest;
import com.seibox.seibox.common.ApiResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuthIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM mini_refresh_token");
        jdbc.update("DELETE FROM mini_developer_profile");
        jdbc.update("DELETE FROM mini_game_screenshot");
        jdbc.update("DELETE FROM mini_game_tag");
        jdbc.update("DELETE FROM mini_game_version");
        jdbc.update("DELETE FROM mini_file_object");
        jdbc.update("DELETE FROM mini_game");
        jdbc.update("DELETE FROM mini_user WHERE username LIKE 'auth-test-%'");
    }

    @Test
    void register_shouldCreateUserAndReturnTokens() {
        var request = new RegisterRequest("auth-test-user", "password123", "TestNick");

        ResponseEntity<ApiResponse> response = restTemplate.postForEntity(
                "/api/auth/register", request, ApiResponse.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        String storedPw = jdbc.queryForObject(
                "SELECT password FROM mini_user WHERE username = ?", String.class, "auth-test-user"
        );
        assertThat(storedPw).startsWith("$2a$");
    }

    @Test
    void register_shouldRejectDuplicateUsername() {
        restTemplate.postForEntity("/api/auth/register",
                new RegisterRequest("auth-test-dup", "pass123", "Dup"), ApiResponse.class);
        var response = restTemplate.postForEntity(
                "/api/auth/register",
                new RegisterRequest("auth-test-dup", "other456", "Dup2"), ApiResponse.class
        );
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isNotEqualTo(0);
    }

    @Test
    void register_shouldRejectShortPassword() {
        var response = restTemplate.postForEntity(
                "/api/auth/register",
                new RegisterRequest("auth-test-short", "12345", "Nick"), ApiResponse.class
        );
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isNotEqualTo(0);
    }

    @Test
    void login_shouldReturnTokensForValidCredentials() {
        registerUser("auth-test-loginuser", "password123");

        var request = new LoginRequest("auth-test-loginuser", "password123");
        ResponseEntity<ApiResponse> response = restTemplate.postForEntity(
                "/api/auth/login", request, ApiResponse.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo(0);
    }

    @Test
    void login_shouldRejectWrongPassword() {
        registerUser("auth-test-wrongpw", "correct");
        var response = restTemplate.postForEntity(
                "/api/auth/login",
                new LoginRequest("auth-test-wrongpw", "wrong"), ApiResponse.class
        );
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isNotEqualTo(0);
    }

    @Test
    void developerApi_shouldRejectWithoutToken() {
        ResponseEntity<String> response = restTemplate.getForEntity(
                "/api/developer/games", String.class
        );
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void developerApi_shouldAcceptValidToken() {
        String token = loginAndGetAccessToken("auth-test-devapi", "password123");

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        ResponseEntity<String> response = restTemplate.exchange(
                "/api/developer/games", HttpMethod.GET,
                new HttpEntity<>(headers), String.class
        );

        assertThat(response.getStatusCode()).isNotEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void refresh_shouldIssueNewTokenPair() {
        String refreshToken = registerAndGetRefreshToken("auth-test-refresh", "pass123");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"refreshToken\":\"" + refreshToken + "\"}";
        ResponseEntity<String> response = restTemplate.postForEntity(
                "/api/auth/refresh",
                new HttpEntity<>(body, headers), String.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void refresh_shouldRejectReusedToken() {
        String refreshToken = registerAndGetRefreshToken("auth-test-replay", "pass123");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"refreshToken\":\"" + refreshToken + "\"}";

        restTemplate.postForEntity("/api/auth/refresh",
                new HttpEntity<>(body, headers), String.class);

        ResponseEntity<String> response2 = restTemplate.postForEntity(
                "/api/auth/refresh",
                new HttpEntity<>(body, headers), String.class
        );
        assertThat(response2.getBody()).contains("REPLAY");
    }

    @Test
    void me_shouldReturnCurrentUser() {
        String token = loginAndGetAccessToken("auth-test-meuser", "pass123");

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        ResponseEntity<String> response = restTemplate.exchange(
                "/api/auth/me", HttpMethod.GET,
                new HttpEntity<>(headers), String.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("auth-test-meuser");
    }

    private void registerUser(String username, String password) {
        restTemplate.postForEntity("/api/auth/register",
                new RegisterRequest(username, password, username), ApiResponse.class);
    }

    private String loginAndGetAccessToken(String username, String password) {
        registerUser(username, password);
        ResponseEntity<ApiResponse> response = restTemplate.postForEntity(
                "/api/auth/login",
                new LoginRequest(username, password), ApiResponse.class
        );
        assertThat(response.getBody()).isNotNull();
        // Extract accessToken from data field
        return extractAccessToken(response.getBody());
    }

    private String registerAndGetRefreshToken(String username, String password) {
        ResponseEntity<ApiResponse> response = restTemplate.postForEntity(
                "/api/auth/register",
                new RegisterRequest(username, password, username), ApiResponse.class
        );
        assertThat(response.getBody()).isNotNull();
        return extractRefreshToken(response.getBody());
    }

    @SuppressWarnings("unchecked")
    private String extractAccessToken(ApiResponse<?> response) {
        var data = (java.util.Map<String, Object>) response.data();
        return (String) data.get("accessToken");
    }

    @SuppressWarnings("unchecked")
    private String extractRefreshToken(ApiResponse<?> response) {
        var data = (java.util.Map<String, Object>) response.data();
        return (String) data.get("refreshToken");
    }
}
