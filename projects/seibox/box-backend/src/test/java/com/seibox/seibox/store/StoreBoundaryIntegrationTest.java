package com.seibox.seibox.store;

import com.seibox.seibox.auth.dto.LoginRequest;
import com.seibox.seibox.auth.dto.RegisterRequest;
import com.seibox.seibox.common.ApiResponse;
import com.seibox.seibox.store.developer.dto.CreateGameRequest;
import com.seibox.seibox.store.developer.dto.PublishRequest;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class StoreBoundaryIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() throws IOException {
        jdbc.update("DELETE FROM mini_refresh_token");
        jdbc.update("DELETE FROM mini_game_version");
        jdbc.update("DELETE FROM mini_file_object");
        jdbc.update("DELETE FROM mini_game");
        jdbc.update("DELETE FROM mini_user WHERE username LIKE 'store-test-%'");

        Path testStorage = Path.of("data", "test-storage", "objects", "store-boundary");
        deleteDirectoryIfExists(testStorage);
        Files.createDirectories(testStorage);
    }

    @Test
    void developerShouldRejectCrossOwnerVersionActions() {
        String ownerToken = registerAndGetAccessToken("store-test-owner-a");
        String intruderToken = registerAndGetAccessToken("store-test-intruder-a");
        Long ownerGameId = createGame(ownerToken, "owner-game-a");

        HttpHeaders headers = bearerJsonHeaders(intruderToken);

        ResponseEntity<String> listResponse = restTemplate.exchange(
                "/api/developer/games/" + ownerGameId + "/versions",
                HttpMethod.GET,
                new HttpEntity<>(headers),
                String.class
        );
        assertThat(listResponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(listResponse.getBody()).contains("GAME_FORBIDDEN");

        ResponseEntity<String> publishResponse = restTemplate.exchange(
                "/api/developer/games/" + ownerGameId + "/versions/publish",
                HttpMethod.POST,
                new HttpEntity<>(new PublishRequest("dummy-token", "1.0.0", "release", false), headers),
                String.class
        );
        assertThat(publishResponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(publishResponse.getBody()).contains("GAME_FORBIDDEN");

        ResponseEntity<String> deleteResponse = restTemplate.exchange(
                "/api/developer/games/" + ownerGameId + "/versions/1.0.0",
                HttpMethod.DELETE,
                new HttpEntity<>(headers),
                String.class
        );
        assertThat(deleteResponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(deleteResponse.getBody()).contains("GAME_FORBIDDEN");
    }

    @Test
    void clientShouldOnlyExposePublishedAndReadyGames() throws Exception {
        Long developerId = seedUser("store-test-client-owner");

        SeededGame publishedReady = seedGameWithVersion(
                developerId,
                "Published Ready",
                "published",
                "1.0.0",
                "ready",
                true
        );
        SeededGame draftReady = seedGameWithVersion(
                developerId,
                "Draft Ready",
                "draft",
                "1.0.0",
                "ready",
                false
        );
        SeededGame archivedReady = seedGameWithVersion(
                developerId,
                "Archived Ready",
                "archived",
                "1.0.0",
                "ready",
                false
        );
        SeededGame publishedProcessing = seedGameWithVersion(
                developerId,
                "Published Processing",
                "published",
                "2.0.0",
                "processing",
                false
        );

        ResponseEntity<String> listResponse = restTemplate.getForEntity("/api/client/games", String.class);
        assertThat(listResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(listResponse.getBody()).contains("Published Ready");
        assertThat(listResponse.getBody()).doesNotContain("Draft Ready");
        assertThat(listResponse.getBody()).doesNotContain("Archived Ready");
        assertThat(listResponse.getBody()).doesNotContain("Published Processing");

        ResponseEntity<String> resolveResponse = restTemplate.getForEntity(
                "/api/client/games/" + publishedReady.gameId() + "/resolve?current_version=1.0.0",
                String.class
        );
        assertThat(resolveResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resolveResponse.getBody()).contains("\"needUpdate\":false");
        assertThat(resolveResponse.getBody()).contains("\"latestVersion\":\"1.0.0\"");

        ResponseEntity<String> draftResolveResponse = restTemplate.getForEntity(
                "/api/client/games/" + draftReady.gameId() + "/resolve?current_version=",
                String.class
        );
        assertThat(draftResolveResponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(draftResolveResponse.getBody()).contains("GAME_NOT_FOUND");

        ResponseEntity<String> archivedResolveResponse = restTemplate.getForEntity(
                "/api/client/games/" + archivedReady.gameId() + "/resolve?current_version=",
                String.class
        );
        assertThat(archivedResolveResponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(archivedResolveResponse.getBody()).contains("GAME_NOT_FOUND");

        ResponseEntity<String> processingResolveResponse = restTemplate.getForEntity(
                "/api/client/games/" + publishedProcessing.gameId() + "/resolve?current_version=",
                String.class
        );
        assertThat(processingResolveResponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(processingResolveResponse.getBody()).contains("GAME_NOT_FOUND");

        ResponseEntity<String> draftDownloadResponse = restTemplate.getForEntity(
                "/api/client/games/" + draftReady.gameId() + "/versions/1.0.0/package",
                String.class
        );
        assertThat(draftDownloadResponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(draftDownloadResponse.getBody()).contains("VERSION_NOT_FOUND");

        ResponseEntity<byte[]> downloadResponse = restTemplate.exchange(
                "/api/client/games/" + publishedReady.gameId() + "/versions/1.0.0/package",
                HttpMethod.GET,
                HttpEntity.EMPTY,
                byte[].class
        );
        assertThat(downloadResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(downloadResponse.getHeaders().getFirst("X-Content-SHA256")).isEqualTo(publishedReady.sha256());
        assertThat(downloadResponse.getBody()).isNotNull();
        assertThat(downloadResponse.getBody()).isNotEmpty();
    }

    private String registerAndGetAccessToken(String username) {
        ResponseEntity<ApiResponse> response = restTemplate.postForEntity(
                "/api/auth/register",
                new RegisterRequest(username, "password123", username),
                ApiResponse.class
        );
        assertThat(response.getBody()).isNotNull();
        return extractAccessToken(response.getBody());
    }

    private Long createGame(String accessToken, String name) {
        HttpHeaders headers = bearerJsonHeaders(accessToken);
        ResponseEntity<ApiResponse> response = restTemplate.exchange(
                "/api/developer/games",
                HttpMethod.POST,
                new HttpEntity<>(new CreateGameRequest(name, "desc", "casual", ""), headers),
                ApiResponse.class
        );
        assertThat(response.getBody()).isNotNull();
        Map<String, Object> data = extractDataMap(response.getBody());
        return ((Number) data.get("id")).longValue();
    }

    private Long seedUser(String username) {
        return jdbc.queryForObject(
                """
                INSERT INTO mini_user (username, password, nickname, role)
                VALUES (?, ?, ?, 'user')
                RETURNING id
                """,
                Long.class,
                username,
                "{noop}password123",
                username
        );
    }

    private SeededGame seedGameWithVersion(
            Long developerId,
            String name,
            String status,
            String version,
            String versionStatus,
            boolean createRealFile
    ) throws IOException, NoSuchAlgorithmException {
        Long gameId = jdbc.queryForObject(
                """
                INSERT INTO mini_game
                    (name, description, developer_id, category, icon_url, status, install_count, latest_version, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 0, ?, now(), now())
                RETURNING id
                """,
                Long.class,
                name,
                name + " description",
                developerId,
                "casual",
                "",
                status,
                version
        );

        String filePath = "objects/store-boundary/" + UUID.randomUUID() + ".zip";
        Path absoluteFile = Path.of("data", "test-storage", filePath);
        Files.createDirectories(absoluteFile.getParent());

        String content = name + "-" + version + "-" + Instant.now();
        if (createRealFile) {
            Files.writeString(absoluteFile, content, StandardCharsets.UTF_8);
        } else {
            Files.writeString(absoluteFile, "placeholder", StandardCharsets.UTF_8);
        }

        byte[] bytes = Files.readAllBytes(absoluteFile);
        String sha256 = sha256Hex(bytes);

        jdbc.update(
                """
                INSERT INTO mini_game_version
                    (game_id, version, file_path, file_size_bytes, sha256, changelog,
                     force_update, status, manifest_name, entry_file, asset_count, created_at)
                VALUES (?, ?, ?, ?, ?, ?, false, ?, ?, ?, ?, now())
                """,
                gameId,
                version,
                filePath,
                bytes.length,
                sha256,
                "changelog",
                versionStatus,
                "manifest.json",
                "index.html",
                1
        );

        return new SeededGame(gameId, version, sha256, filePath);
    }

    private HttpHeaders bearerJsonHeaders(String accessToken) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    @SuppressWarnings("unchecked")
    private String extractAccessToken(ApiResponse response) {
        return (String) ((Map<String, Object>) response.data()).get("accessToken");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> extractDataMap(ApiResponse response) {
        return (Map<String, Object>) response.data();
    }

    private String sha256Hex(byte[] bytes) throws NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(digest.digest(bytes));
    }

    private void deleteDirectoryIfExists(Path path) throws IOException {
        if (!Files.exists(path)) {
            return;
        }
        try (var stream = Files.walk(path)) {
            stream.sorted((a, b) -> b.compareTo(a))
                    .forEach(current -> {
                        try {
                            Files.deleteIfExists(current);
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                    });
        }
    }

    private record SeededGame(Long gameId, String version, String sha256, String filePath) {
    }
}
