package com.seibox.seibox.store;

import com.seibox.seibox.store.dto.GameManifest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringJUnitConfig(GamePackageValidator.class)
class GamePackageValidatorTest {

    @Autowired
    private GamePackageValidator validator;

    @Test
    void validate_shouldAcceptValidH5Package(@TempDir Path tempDir) throws Exception {
        String manifestJson = """
                {"name":"test","version":"1.0.0","type":"h5","entry":"index.html","permissions":["storage"]}""";
        String indexHtml = "<html></html>";
        Path zip = createZip(tempDir.resolve("valid-h5.zip"), Map.of(
                "manifest.json", manifestJson,
                "index.html", indexHtml
        ));

        GamePackageValidator.ValidationResult result = validator.validate(zip, "1.0.0");

        assertThat(result.sha256()).hasSize(64);
        assertThat(result.manifest().type()).isEqualTo("h5");
        assertThat(result.manifest().entry()).isEqualTo("index.html");
        assertThat(result.zipEntries()).contains("manifest.json", "index.html");
        assertThat(result.totalSizeBytes()).isGreaterThan(0);
    }

    @Test
    void validate_shouldAcceptValidFlashPackage(@TempDir Path tempDir) throws Exception {
        String manifestJson = """
                {"name":"test","version":"1.0.0","type":"flash","entry":"game.swf","permissions":[]}""";
        Path zip = createZip(tempDir.resolve("valid-flash.zip"), Map.of(
                "manifest.json", manifestJson,
                "game.swf", new byte[]{1, 2, 3}
        ));

        GamePackageValidator.ValidationResult result = validator.validate(zip, "1.0.0");

        assertThat(result.manifest().type()).isEqualTo("flash");
        assertThat(result.zipEntries()).contains("game.swf");
    }

    @Test
    void validate_shouldAcceptWrappedLegacyPackage(@TempDir Path tempDir) throws Exception {
        Path zip = tempDir.resolve("wrapped-legacy.zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zip))) {
            zos.putNextEntry(new ZipEntry("大鱼吃小鱼双人版_a93398s/manifest.json"));
            zos.write("""
                    {"name":"legacy","version":"1.0.0","entry":"大鱼吃小鱼双人版_a93398s.swf","permissions":[]}
                    """.trim().getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("大鱼吃小鱼双人版_a93398s/大鱼吃小鱼双人版_a93398s.swf"));
            zos.write(new byte[]{1, 2, 3});
            zos.closeEntry();
        }

        GamePackageValidator.ValidationResult result = validator.validate(zip, "1.0.0");

        assertThat(result.manifest().type()).isEqualTo("flash");
        assertThat(result.manifest().entry()).isEqualTo("大鱼吃小鱼双人版_a93398s.swf");
        assertThat(result.zipEntries()).contains("manifest.json", "大鱼吃小鱼双人版_a93398s.swf");
    }

    @Test
    void validate_shouldRejectMissingManifest(@TempDir Path tempDir) throws Exception {
        Path zip = createZip(tempDir.resolve("missing-manifest.zip"), Map.of(
                "index.html", "<html></html>"
        ));

        assertValidationFailure(zip, "1.0.0", "MISSING_MANIFEST", "manifest");
    }

    @Test
    void validate_shouldRejectInvalidManifestJson(@TempDir Path tempDir) throws Exception {
        Path zip = createZip(tempDir.resolve("invalid-manifest-json.zip"), Map.of(
                "manifest.json", "{\"name\":\"test\",",
                "index.html", "<html></html>"
        ));

        assertValidationFailure(zip, "1.0.0", "INVALID_MANIFEST_FORMAT", "manifest.json");
    }

    @Test
    void validate_shouldAcceptLegacyManifestWithoutType(@TempDir Path tempDir) throws Exception {
        String manifestJson = """
                {"name":"legacy","version":"1.0.0","entry":"shell.html","permissions":[]}""";
        Path zip = createZip(tempDir.resolve("legacy-manifest.zip"), Map.of(
                "manifest.json", manifestJson,
                "shell.html", "<html></html>"
        ));

        GamePackageValidator.ValidationResult result = validator.validate(zip, "1.0.0");

        assertThat(result.manifest().type()).isEqualTo("h5");
        assertThat(result.manifest().entry()).isEqualTo("shell.html");
    }

    @Test
    void validate_shouldRejectVersionMismatch(@TempDir Path tempDir) throws Exception {
        Path zip = createZip(tempDir.resolve("version-mismatch.zip"), Map.of(
                "manifest.json", """
                        {"name":"test","version":"2.0.0","type":"h5","entry":"index.html","permissions":[]}""",
                "index.html", "<html></html>"
        ));

        assertValidationFailure(zip, "1.0.0", "VERSION_MISMATCH", "版本");
    }

    @Test
    void validate_shouldRejectFlashEntryThatIsNotSwf(@TempDir Path tempDir) throws Exception {
        Path zip = createZip(tempDir.resolve("flash-entry-wrong.zip"), Map.of(
                "manifest.json", """
                        {"name":"test","version":"1.0.0","type":"flash","entry":"index.html","permissions":[]}""",
                "index.html", "<html></html>"
        ));

        assertValidationFailure(zip, "1.0.0", "INVALID_ENTRY_TYPE", "Flash");
    }

    @Test
    void validate_shouldRejectH5EntryThatIsNotHtml(@TempDir Path tempDir) throws Exception {
        Path zip = createZip(tempDir.resolve("h5-entry-wrong.zip"), Map.of(
                "manifest.json", """
                        {"name":"test","version":"1.0.0","type":"h5","entry":"game.swf","permissions":[]}""",
                "game.swf", new byte[]{1, 2, 3}
        ));

        assertValidationFailure(zip, "1.0.0", "INVALID_ENTRY_TYPE", "H5");
    }

    @Test
    void validate_shouldRejectPathTraversal(@TempDir Path tempDir) throws Exception {
        Path zip = tempDir.resolve("path-traversal.zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zip))) {
            zos.putNextEntry(new ZipEntry("../../../etc/hacked"));
            zos.write("evil".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }

        assertValidationFailure(zip, "1.0.0", "PATH_TRAVERSAL_DETECTED", "路径");
    }

    @Test
    void quickCheck_shouldAcceptValidZip(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("valid-header.zip");
        byte[] content = new byte[100];
        content[0] = 0x50;
        content[1] = 0x4B;
        content[2] = 0x03;
        content[3] = 0x04;
        Files.write(file, content);

        validator.quickCheck(file, 200 * 1024 * 1024);
    }

    @Test
    void quickCheck_shouldRejectNonZipFile(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("not-zip.bin");
        Files.writeString(file, "this is not a zip file");

        assertThatThrownBy(() -> validator.quickCheck(file, 1024))
                .isInstanceOfSatisfying(PackageValidationException.class, e -> {
                    assertThat(e.getCode()).isEqualTo("INVALID_FILE_FORMAT");
                    assertThat(e.getMessage()).containsIgnoringCase("zip");
                });
    }

    @Test
    void manifest_shouldRejectBlankName() {
        GameManifest manifest = new GameManifest("", "1.0.0", "h5", "index.html", List.of(), null);

        assertThatThrownBy(manifest::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("name");
    }

    @Test
    void manifest_shouldRejectUnsupportedType() {
        GameManifest manifest = new GameManifest("test", "1.0.0", "unknown", "index.html", List.of(), null);

        assertThatThrownBy(manifest::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("type");
    }

    private void assertValidationFailure(Path zip, String expectedVersion, String expectedCode, String messageKeyword) {
        assertThatThrownBy(() -> validator.validate(zip, expectedVersion))
                .isInstanceOfSatisfying(PackageValidationException.class, e -> {
                    assertThat(e.getCode()).isEqualTo(expectedCode);
                    assertThat(e.getMessage()).containsIgnoringCase(messageKeyword);
                });
    }

    private Path createZip(Path zipPath, Map<String, Object> entries) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
            for (Map.Entry<String, Object> entry : entries.entrySet()) {
                zos.putNextEntry(new ZipEntry(entry.getKey()));
                Object content = entry.getValue();
                if (content instanceof String text) {
                    zos.write(text.getBytes(StandardCharsets.UTF_8));
                } else if (content instanceof byte[] bytes) {
                    zos.write(bytes);
                } else {
                    throw new IllegalArgumentException("Unsupported zip entry content: " + content);
                }
                zos.closeEntry();
            }
        }
        return zipPath;
    }
}
