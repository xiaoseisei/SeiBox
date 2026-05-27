package com.seibox.seibox.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * {@link StorageService} 的本地文件系统实现。
 *
 * <p>所有业务路径都必须相对 {@code storage.root} 解析，
 * 这样调用方不会误把文件写到托管目录之外。
 */
@Service
public class LocalStorageService implements StorageService {

    private static final Logger log = LoggerFactory.getLogger(LocalStorageService.class);

    final Path rootDir;

    public LocalStorageService(@Value("${storage.root:./data/storage}") String rootPath) {
        this.rootDir = resolveStorageRoot(rootPath);
        try {
            Files.createDirectories(rootDir);
            Files.createDirectories(rootDir.resolve("temp"));
            Files.createDirectories(rootDir.resolve("objects"));
            Files.createDirectories(rootDir.resolve("games"));
        } catch (IOException e) {
            throw new StorageException("STORAGE_INIT_FAILED", "Storage root init failed: " + rootDir, e);
        }
        log.info("Local storage initialized: configuredRoot={}, resolvedRoot={}", rootPath, rootDir);
    }

    @Override
    public TempFileResult storeTemp(InputStream inputStream, String originalName, String namespace) {
        String fileId = UUID.randomUUID().toString();
        String filename = fileId + "_" + sanitizeName(originalName);
        String tempKey = Path.of("temp").resolve(namespace).resolve(filename).toString();
        Path tempFile = rootDir.resolve(tempKey);

        try {
            Files.createDirectories(tempFile.getParent());
            long size = Files.copy(inputStream, tempFile, StandardCopyOption.REPLACE_EXISTING);
            log.debug("Stored temp file: {} ({} bytes)", tempFile, size);
            return new TempFileResult(tempKey, tempFile, size);
        } catch (IOException e) {
            throw new StorageException("STORE_TEMP_FAILED", "Temp file storage failed", e);
        }
    }

    @Override
    public StoredFile moveToPermanent(String tempKey, Path targetPath) {
        Path source = resolveInRoot(Path.of(tempKey));
        if (!Files.exists(source)) {
            throw new StorageException("TEMP_NOT_FOUND", "Temp file does not exist: " + tempKey);
        }

        Path target = resolveInRoot(targetPath);
        try {
            Files.createDirectories(target.getParent());
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
            long size = Files.size(target);
            String sha256 = FileHashUtil.sha256(target);
            log.info("Moved file to permanent storage: {} -> {} (sha256={})",
                    source.getFileName(), targetPath, sha256);
            return new StoredFile(rootDir.relativize(target), size, sha256);
        } catch (IOException e) {
            throw new StorageException("MOVE_FAILED", "File move failed: " + tempKey, e);
        }
    }

    @Override
    public void decompress(Path zipPath, Path targetDir) {
        Path absoluteZip = resolveInRoot(zipPath);
        Path absoluteTarget = resolveInRoot(targetDir);

        if (!Files.exists(absoluteZip)) {
            throw new StorageException("FILE_NOT_FOUND", "Zip file does not exist: " + absoluteZip);
        }

        try {
            Files.createDirectories(absoluteTarget);
        } catch (IOException e) {
            throw new StorageException("DECOMPRESS_FAILED",
                    "Cannot create target dir: " + absoluteTarget, e);
        }

        try (ZipInputStream zis = new ZipInputStream(
                new BufferedInputStream(Files.newInputStream(absoluteZip)))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String name = entry.getName();

                if (name.contains("..")) {
                    throw new StorageException("PATH_TRAVERSAL_DETECTED",
                            "Archive contains path traversal: " + name);
                }

                Path entryPath = absoluteTarget.resolve(name).normalize();
                if (!entryPath.startsWith(absoluteTarget)) {
                    throw new StorageException("PATH_TRAVERSAL_DETECTED",
                            "Archive entry escapes target dir: " + name);
                }

                if (entry.isDirectory()) {
                    Files.createDirectories(entryPath);
                } else {
                    Files.createDirectories(entryPath.getParent());
                    Files.copy(zis, entryPath, StandardCopyOption.REPLACE_EXISTING);
                }
                zis.closeEntry();
            }
            log.info("Decompressed archive: {} -> {}", zipPath, targetDir);
        } catch (IOException e) {
            throw new StorageException("DECOMPRESS_FAILED", "Decompress failed: " + zipPath, e);
        }
    }

    @Override
    public DownloadResource getDownloadResource(Path objectPath) {
        Path absolute = resolveInRoot(objectPath);
        if (!Files.exists(absolute)) {
            throw new StorageException("RESOURCE_NOT_FOUND", "Resource does not exist: " + objectPath);
        }
        try {
            long size = Files.size(absolute);
            String sha256 = FileHashUtil.sha256(absolute);
            return new DownloadResource(
                    openDownloadInputStream(absolute),
                    size,
                    sha256,
                    "application/octet-stream"
            );
        } catch (IOException e) {
            throw new StorageException("RESOURCE_READ_FAILED", "Resource read failed: " + objectPath, e);
        }
    }

    @Override
    public InputStream getDownloadStream(Path objectPath, Long start, Long end) {
        Path absolute = resolveInRoot(objectPath);
        if (!Files.exists(absolute)) {
            throw new StorageException("RESOURCE_NOT_FOUND", "Resource does not exist: " + objectPath);
        }

        try {
            long fileSize = Files.size(absolute);
            long offset = (start != null && start > 0) ? start : 0;

            // 在创建受限输入流前，先用真实文件大小校验 Range。
            // 这样后续控制器按 Range 计算 Content-Length 时，
            // 就不会出现“响应头长度”和“实际响应体长度”不一致的问题。
            if (offset >= fileSize) {
                throw new StorageException("RANGE_NOT_SATISFIABLE",
                        "Range start is outside file: start=" + offset + ", fileSize=" + fileSize);
            }
            if (end != null) {
                if (end < offset) {
                    throw new StorageException("RANGE_NOT_SATISFIABLE",
                            "Invalid range: start=" + offset + ", end=" + end);
                }
                if (end >= fileSize) {
                    throw new StorageException("RANGE_NOT_SATISFIABLE",
                            "Range end is outside file: end=" + end + ", fileSize=" + fileSize);
                }
            }

            InputStream stream = openDownloadInputStream(absolute);
            if (offset > 0) {
                // InputStream.skip(...) 只承诺“尽量跳过”，并不保证一次就跳满。
                // 对二进制分片下载来说，必须循环跳过直到抵达精确偏移，
                // 否则后续返回的字节段可能长度正确、内容却从错误位置开始。
                skipFully(stream, offset, fileSize);
            }

            long length = fileSize - offset;
            if (end != null) {
                length = end - offset + 1;
            }

            return new BoundedInputStream(stream, length);
        } catch (IOException e) {
            throw new StorageException("STREAM_FAILED", "Stream read failed: " + objectPath, e);
        }
    }

    @Override
    public long getFileSize(Path objectPath) {
        Path absolute = resolveInRoot(objectPath);
        try {
            return Files.size(absolute);
        } catch (IOException e) {
            throw new StorageException("SIZE_FAILED", "Get file size failed: " + objectPath, e);
        }
    }

    @Override
    public void cleanOldVersions(Path gamePath, Set<String> versionsToKeep) {
        Path absolute = resolveInRoot(gamePath);
        if (!Files.exists(absolute)) {
            return;
        }

        try (var entries = Files.list(absolute)) {
            entries.filter(Files::isDirectory).forEach(dir -> {
                String dirName = dir.getFileName().toString();
                if (!versionsToKeep.contains(dirName)) {
                    try {
                        deleteRecursive(dir);
                        // 只有递归删除完整成功后，才能记录“淘汰成功”日志，
                        // 否则日志会误导后续排障。
                        log.info("Evicted old version: {}", dir);
                    } catch (IOException e) {
                        throw new StorageException("CLEAN_FAILED", "Failed to delete version dir: " + dir, e);
                    }
                }
            });
        } catch (StorageException e) {
            throw e;
        } catch (IOException e) {
            throw new StorageException("CLEAN_FAILED", "Version cleanup failed: " + gamePath, e);
        }
    }

    Path resolveStorageRoot(String configuredRoot) {
        Path configuredPath = Path.of(configuredRoot).normalize();
        if (configuredPath.isAbsolute()) {
            return configuredPath;
        }
        return resolveModuleBaseDir().resolve(configuredPath).normalize();
    }

    Path resolveModuleBaseDir() {
        try {
            Path codeSource = Path.of(
                    LocalStorageService.class.getProtectionDomain().getCodeSource().getLocation().toURI()
            ).toAbsolutePath().normalize();

            if (Files.isRegularFile(codeSource)) {
                Path parentDir = codeSource.getParent();
                if (parentDir != null && "target".equals(parentDir.getFileName().toString())) {
                    return parentDir.getParent() != null ? parentDir.getParent() : parentDir;
                }
                return parentDir != null ? parentDir : codeSource.getParent();
            }

            if (codeSource.endsWith(Path.of("target", "classes"))
                    || codeSource.endsWith(Path.of("target", "test-classes"))) {
                return codeSource.getParent().getParent();
            }

            return codeSource;
        } catch (URISyntaxException e) {
            throw new StorageException("STORAGE_INIT_FAILED", "Unable to resolve module base directory", e);
        }
    }

    private Path resolveInRoot(Path path) {
        if (path.isAbsolute()) {
            throw new StorageException("PATH_TRAVERSAL",
                    "Absolute paths are not allowed relative to storage.root: " + path);
        }
        Path resolved = rootDir.resolve(path).normalize();
        if (!resolved.startsWith(rootDir)) {
            throw new StorageException("PATH_TRAVERSAL", "Path escapes storage root: " + path);
        }
        return resolved;
    }

    private void deleteRecursive(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }

        try (var files = Files.walk(dir)) {
            // 必须先删子节点、再删父目录，才能一次性清掉嵌套版本目录。
            for (Path path : (Iterable<Path>) files.sorted(Comparator.reverseOrder())::iterator) {
                deletePath(path);
            }
        }

        // 再做一次最终确认，避免文件系统仍残留目标目录时，
        // 上层却把这次淘汰当成成功处理。
        if (Files.exists(dir)) {
            throw new IOException("Directory still exists after delete attempt: " + dir);
        }
    }

    void deletePath(Path path) throws IOException {
        Files.delete(path);
    }

    InputStream openDownloadInputStream(Path absolutePath) throws IOException {
        return new BufferedInputStream(Files.newInputStream(absolutePath));
    }

    void skipFully(InputStream stream, long offset, long fileSize) throws IOException {
        long remaining = offset;
        while (remaining > 0) {
            long skipped = stream.skip(remaining);
            if (skipped > 0) {
                remaining -= skipped;
                continue;
            }

            int nextByte = stream.read();
            if (nextByte == -1) {
                stream.close();
                throw new StorageException("RANGE_NOT_SATISFIABLE",
                        "Unable to skip to offset " + offset + " for fileSize=" + fileSize);
            }
            remaining--;
        }
    }

    private static class BoundedInputStream extends InputStream {
        private final InputStream delegate;
        private long remaining;

        BoundedInputStream(InputStream delegate, long length) {
            this.delegate = delegate;
            this.remaining = length;
        }

        @Override
        public int read() throws IOException {
            if (remaining <= 0) {
                return -1;
            }
            int b = delegate.read();
            if (b >= 0) {
                remaining--;
            }
            return b;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (remaining <= 0) {
                return -1;
            }
            int toRead = (int) Math.min(len, remaining);
            int n = delegate.read(b, off, toRead);
            if (n > 0) {
                remaining -= n;
            }
            return n;
        }

        @Override
        public void close() throws IOException {
            delegate.close();
        }
    }

    private String sanitizeName(String name) {
        return name.replaceAll("[^a-zA-Z0-9._\\-]", "_");
    }

    public Path getRootDir() {
        return rootDir;
    }
}
