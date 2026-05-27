package com.seibox.seibox.storage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.io.ByteArrayInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringJUnitConfig(LocalStorageService.class)
@TestPropertySource(properties = "storage.root=./data/test-storage")
class LocalStorageServiceTest {

    @Autowired
    private LocalStorageService storage;

    @BeforeEach
    void cleanStorage() throws Exception {
        Path root = storage.rootDir;
        if (Files.exists(root)) {
            try (var dirs = Files.list(root)) {
                for (Path sub : (Iterable<Path>) dirs::iterator) {
                    try (var walk = Files.walk(sub)) {
                        for (Path path : (Iterable<Path>) walk.sorted(Comparator.reverseOrder())::iterator) {
                            Files.deleteIfExists(path);
                        }
                    }
                }
            }
        }

        Files.createDirectories(root.resolve("temp"));
        Files.createDirectories(root.resolve("objects"));
        Files.createDirectories(root.resolve("games"));
    }

    @Test
    void storeTemp_shouldWriteFileAndReturnMetadata() {
        byte[] data = "Hello, SeiBox!".getBytes(StandardCharsets.UTF_8);

        StorageService.TempFileResult result = storage.storeTemp(
                new ByteArrayInputStream(data), "test.zip", "game-upload/1");

        assertThat(result.tempKey()).isNotEmpty();
        assertThat(result.sizeBytes()).isEqualTo(data.length);
        assertThat(Files.exists(result.tempPath())).isTrue();
    }

    @Test
    void storeTemp_shouldCreateNamespaceDirectories() {
        byte[] data = "test".getBytes(StandardCharsets.UTF_8);

        StorageService.TempFileResult result = storage.storeTemp(
                new ByteArrayInputStream(data), "game.zip", "game-upload/42");

        assertThat(result.tempPath().getParent()).exists();
        assertThat(result.tempPath().getParent().toString()).contains("game-upload").contains("42");
    }

    @Test
    void resolveStorageRoot_shouldAnchorRelativePathToModuleDirectory() {
        Path expected = storage.resolveModuleBaseDir().resolve("data/test-storage").normalize();

        assertThat(storage.resolveStorageRoot("./data/test-storage")).isEqualTo(expected);
    }

    @Test
    void resolveStorageRoot_shouldKeepAbsolutePathUnchanged(@TempDir Path tempDir) {
        assertThat(storage.resolveStorageRoot(tempDir.toString())).isEqualTo(tempDir.normalize());
    }

    @Test
    void moveToPermanent_shouldMoveFileAndReturnSha256() {
        byte[] data = "permanent content".getBytes(StandardCharsets.UTF_8);
        StorageService.TempFileResult temp = storage.storeTemp(
                new ByteArrayInputStream(data), "game.zip", "game-upload/1");

        StorageService.StoredFile stored = storage.moveToPermanent(
                temp.tempKey(), Path.of("objects/ab/abc123"));

        assertThat(stored.sha256()).isNotEmpty();
        assertThat(stored.sha256()).hasSize(64);
        assertThat(stored.sizeBytes()).isEqualTo(data.length);
        assertThat(Files.exists(storage.rootDir.resolve("objects/ab/abc123"))).isTrue();
        assertThat(Files.exists(temp.tempPath())).isFalse();
    }

    @Test
    void moveToPermanent_shouldRejectPathTraversal() {
        byte[] data = "test".getBytes(StandardCharsets.UTF_8);
        StorageService.TempFileResult temp = storage.storeTemp(
                new ByteArrayInputStream(data), "test.zip", "test");

        assertThatThrownBy(() -> storage.moveToPermanent(
                temp.tempKey(), Path.of("../../etc/passwd")))
                .isInstanceOfSatisfying(StorageException.class, e ->
                        assertThat(e.getCode()).isEqualTo("PATH_TRAVERSAL"));
    }

    @Test
    void decompress_shouldExtractZipContents() throws Exception {
        Path zipPath = storage.rootDir.resolve("test-game.zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
            zos.putNextEntry(new ZipEntry("shell.html"));
            zos.write("<html></html>".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("manifest.json"));
            zos.write("{\"name\":\"test\"}".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("assets/icon.png"));
            zos.write(new byte[]{1, 2, 3});
            zos.closeEntry();
        }

        storage.decompress(Path.of("test-game.zip"), Path.of("games/1/v1.0.0/full"));

        Path outputDir = storage.rootDir.resolve("games/1/v1.0.0/full");
        assertThat(Files.exists(outputDir.resolve("shell.html"))).isTrue();
        assertThat(Files.exists(outputDir.resolve("manifest.json"))).isTrue();
        assertThat(Files.exists(outputDir.resolve("assets/icon.png"))).isTrue();
    }

    @Test
    void decompress_shouldRejectPathTraversal() throws Exception {
        Path zipPath = storage.rootDir.resolve("evil.zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
            zos.putNextEntry(new ZipEntry("../../../etc/hacked"));
            zos.write("evil".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }

        assertThatThrownBy(() -> storage.decompress(
                Path.of("evil.zip"), Path.of("games/1/v1.0.0/full")))
                .isInstanceOfSatisfying(StorageException.class, e ->
                        assertThat(e.getCode()).isEqualTo("PATH_TRAVERSAL_DETECTED"));
    }

    @Test
    void getDownloadResource_shouldReturnStreamAndMetadata() throws Exception {
        byte[] data = "downloadable content".getBytes(StandardCharsets.UTF_8);
        Path file = storage.rootDir.resolve("objects/cd/cd456");
        Files.createDirectories(file.getParent());
        Files.write(file, data);

        try (StorageService.DownloadResource resource = storage.getDownloadResource(
                Path.of("objects/cd/cd456"))) {
            assertThat(resource.contentLength()).isEqualTo(data.length);
            assertThat(resource.sha256()).hasSize(64);
            assertThat(resource.inputStream().readAllBytes()).isEqualTo(data);
        }
    }

    @Test
    void getDownloadResource_shouldThrowWhenNotFound() {
        assertThatThrownBy(() -> storage.getDownloadResource(Path.of("nonexistent")))
                .isInstanceOfSatisfying(StorageException.class, e ->
                        assertThat(e.getCode()).isEqualTo("RESOURCE_NOT_FOUND"));
    }

    @Test
    void getDownloadStream_shouldSupportRangeStart() throws Exception {
        byte[] data = "0123456789".getBytes(StandardCharsets.UTF_8);
        Path file = storage.rootDir.resolve("objects/ef/ef789");
        Files.createDirectories(file.getParent());
        Files.write(file, data);

        try (var stream = storage.getDownloadStream(Path.of("objects/ef/ef789"), 3L, null)) {
            byte[] result = stream.readAllBytes();
            assertThat(result).isEqualTo("3456789".getBytes(StandardCharsets.UTF_8));
        }
    }

    @Test
    void getDownloadStream_shouldSupportRangeStartAndEnd() throws Exception {
        byte[] data = "0123456789".getBytes(StandardCharsets.UTF_8);
        Path file = storage.rootDir.resolve("objects/ef/ef890");
        Files.createDirectories(file.getParent());
        Files.write(file, data);

        try (var stream = storage.getDownloadStream(Path.of("objects/ef/ef890"), 3L, 6L)) {
            byte[] result = stream.readAllBytes();
            assertThat(result).isEqualTo("3456".getBytes(StandardCharsets.UTF_8));
            assertThat(result).hasSize(4);
        }
    }

    @Test
    void getDownloadStream_shouldHandleSingleByteRange() throws Exception {
        byte[] data = "0123456789".getBytes(StandardCharsets.UTF_8);
        Path file = storage.rootDir.resolve("objects/ef/ef891");
        Files.createDirectories(file.getParent());
        Files.write(file, data);

        try (var stream = storage.getDownloadStream(Path.of("objects/ef/ef891"), 5L, 5L)) {
            byte[] result = stream.readAllBytes();
            assertThat(result).isEqualTo("5".getBytes(StandardCharsets.UTF_8));
            assertThat(result).hasSize(1);
        }
    }

    @Test
    void getDownloadStream_shouldReassembleSplitRangesToOriginalBytes() throws Exception {
        byte[] original = new byte[996];
        for (int i = 0; i < original.length; i++) {
            original[i] = (byte) (i % 251);
        }

        Path file = storage.rootDir.resolve("objects/ef/ef894");
        Files.createDirectories(file.getParent());
        Files.write(file, original);

        byte[] firstPart;
        try (var stream = storage.getDownloadStream(Path.of("objects/ef/ef894"), 0L, 127L)) {
            firstPart = stream.readAllBytes();
        }

        byte[] secondPart;
        try (var stream = storage.getDownloadStream(Path.of("objects/ef/ef894"), 128L, null)) {
            secondPart = stream.readAllBytes();
        }

        byte[] merged = new byte[firstPart.length + secondPart.length];
        System.arraycopy(firstPart, 0, merged, 0, firstPart.length);
        System.arraycopy(secondPart, 0, merged, firstPart.length, secondPart.length);

        assertThat(firstPart).hasSize(128);
        assertThat(secondPart).hasSize(original.length - 128);
        assertThat(merged).isEqualTo(original);
    }

    @Test
    void getDownloadStream_shouldHandleStreamsThatOnlySkipPartially(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("partial-skip.bin");
        byte[] data = "0123456789".getBytes(StandardCharsets.UTF_8);
        Files.write(file, data);

        LocalStorageService partialSkipStorage = new LocalStorageService(tempDir.toString()) {
            @Override
            InputStream openDownloadInputStream(Path absolutePath) throws IOException {
                return new FilterInputStream(super.openDownloadInputStream(absolutePath)) {
                    @Override
                    public long skip(long n) throws IOException {
                        return super.skip(Math.min(1, n));
                    }
                };
            }
        };

        try (var stream = partialSkipStorage.getDownloadStream(Path.of("partial-skip.bin"), 5L, null)) {
            assertThat(stream.readAllBytes()).isEqualTo("56789".getBytes(StandardCharsets.UTF_8));
        }
    }

    @Test
    void getDownloadStream_shouldRejectEndPastFileSize() throws Exception {
        byte[] data = "0123456789".getBytes(StandardCharsets.UTF_8);
        Path file = storage.rootDir.resolve("objects/ef/ef892");
        Files.createDirectories(file.getParent());
        Files.write(file, data);

        assertThatThrownBy(() -> storage.getDownloadStream(Path.of("objects/ef/ef892"), 3L, 10L))
                .isInstanceOfSatisfying(StorageException.class, e ->
                        assertThat(e.getCode()).isEqualTo("RANGE_NOT_SATISFIABLE"));
    }

    @Test
    void getDownloadStream_shouldRejectEndBeforeStart() throws Exception {
        byte[] data = "0123456789".getBytes(StandardCharsets.UTF_8);
        Path file = storage.rootDir.resolve("objects/ef/ef893");
        Files.createDirectories(file.getParent());
        Files.write(file, data);

        assertThatThrownBy(() -> storage.getDownloadStream(Path.of("objects/ef/ef893"), 7L, 6L))
                .isInstanceOfSatisfying(StorageException.class, e ->
                        assertThat(e.getCode()).isEqualTo("RANGE_NOT_SATISFIABLE"));
    }

    @Test
    void cleanOldVersions_shouldKeepOnlySpecified() throws Exception {
        Path gameDir = storage.rootDir.resolve("games/1");
        Files.createDirectories(gameDir.resolve("v1.0.0"));
        Files.createDirectories(gameDir.resolve("v1.1.0"));
        Files.createDirectories(gameDir.resolve("v1.2.0"));

        storage.cleanOldVersions(Path.of("games/1"), Set.of("v1.2.0", "v1.1.0"));

        assertThat(Files.exists(gameDir.resolve("v1.2.0"))).isTrue();
        assertThat(Files.exists(gameDir.resolve("v1.1.0"))).isTrue();
        assertThat(Files.exists(gameDir.resolve("v1.0.0"))).isFalse();
    }

    @Test
    void cleanOldVersions_shouldThrowWhenDeleteFails(@TempDir Path tempDir) throws Exception {
        LocalStorageService failingStorage = new LocalStorageService(tempDir.toString()) {
            @Override
            void deletePath(Path path) throws IOException {
                if (path.getFileName().toString().equals("v1.0.0")) {
                    throw new IOException("simulated delete failure");
                }
                super.deletePath(path);
            }
        };

        Path gameDir = failingStorage.rootDir.resolve("games/1");
        Files.createDirectories(gameDir.resolve("v1.0.0"));
        Files.createDirectories(gameDir.resolve("v1.1.0"));

        assertThatThrownBy(() -> failingStorage.cleanOldVersions(
                Path.of("games/1"), Set.of("v1.1.0")))
                .isInstanceOfSatisfying(StorageException.class, e ->
                        assertThat(e.getCode()).isEqualTo("CLEAN_FAILED"));
        assertThat(Files.exists(gameDir.resolve("v1.0.0"))).isTrue();
    }

    @Test
    void cleanOldVersions_shouldHandleNonExistentDirectory() {
        storage.cleanOldVersions(Path.of("games/999"), Set.of("v1.0.0"));
    }

    @Test
    void sha256_shouldReturnConsistentHash() throws Exception {
        byte[] data = "consistent".getBytes(StandardCharsets.UTF_8);
        Path file = storage.rootDir.resolve("test.dat");
        Files.write(file, data);

        String hash1 = FileHashUtil.sha256(file);
        String hash2 = FileHashUtil.sha256(file);

        assertThat(hash1).isEqualTo(hash2);
        assertThat(hash1).hasSize(64);
    }

    @Test
    void sha256_shouldProduceDifferentHashForDifferentContent() throws Exception {
        Path file1 = storage.rootDir.resolve("file1.dat");
        Path file2 = storage.rootDir.resolve("file2.dat");
        Files.writeString(file1, "AAA");
        Files.writeString(file2, "BBB");

        assertThat(FileHashUtil.sha256(file1)).isNotEqualTo(FileHashUtil.sha256(file2));
    }
}
