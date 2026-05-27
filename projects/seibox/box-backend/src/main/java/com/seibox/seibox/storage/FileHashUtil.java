package com.seibox.seibox.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * SHA-256 哈希工具。
 * 支持单文件和目录级别计算。
 * 使用 DigestInputStream 实现边读边算, 一次 IO 完成复制+哈希。
 */
public final class FileHashUtil {

    private FileHashUtil() {}

    /**
     * 计算文件的 SHA-256。
     */
    public static String sha256(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            return sha256(in);
        } catch (IOException e) {
            throw new StorageException("SHA256_CALC_FAILED", "无法计算文件哈希: " + file, e);
        }
    }

    /**
     * 从输入流计算 SHA-256。
     * 会读完整个流, 调用方负责关闭流。
     */
    public static String sha256(InputStream inputStream) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            DigestInputStream dis = new DigestInputStream(inputStream, digest);
            byte[] buffer = new byte[8192];
            while (dis.read(buffer) != -1) {
                // 边读边算, 不缓存到内存
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException | IOException e) {
            throw new StorageException("SHA256_CALC_FAILED", "SHA-256 计算失败", e);
        }
    }

    /**
     * 计算目录的 SHA-256。
     * 按相对路径排序后, 依次 hash: 相对路径 + 文件内容(流式)。
     * 目录结构调整时哈希会变化（因路径参与 hash）, 语义更稳定。
     */
    public static String sha256Dir(Path dir) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (var files = Files.walk(dir)
                    .filter(Files::isRegularFile)
                    .sorted()) {
                for (var f : (Iterable<Path>) files::iterator) {
                    Path relativePath = dir.relativize(f);
                    // 路径参与 hash, 确保目录结构变化可检测
                    digest.update(relativePath.toString().getBytes());
                    digest.update((byte) 0);
                    // 流式读取, 避免大文件 OOM
                    try (InputStream in = Files.newInputStream(f)) {
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) != -1) {
                            digest.update(buf, 0, n);
                        }
                    }
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException | IOException e) {
            throw new StorageException("DIR_HASH_FAILED", "目录哈希失败: " + dir, e);
        }
    }
}
