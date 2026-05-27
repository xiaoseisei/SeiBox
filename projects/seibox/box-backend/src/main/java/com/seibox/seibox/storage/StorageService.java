package com.seibox.seibox.storage;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.Set;

/**
 * 文件存储抽象接口。
 * 调用方不关心底层是本地磁盘还是 MinIO/S3。
 * 当前实现: LocalStorageService (本地磁盘)
 * 未来实现: MinioStorageService (对象存储)
 */
public interface StorageService {

    // === 写入 ===

    /**
     * 存储临时上传文件。
     * @param inputStream 上传流 (调用方负责关闭)
     * @param originalName 原始文件名
     * @param namespace 命名空间 (如 "game-upload/1")
     * @return 临时存储结果, 包含 tempKey 用于后续 moveToPermanent
     */
    TempFileResult storeTemp(InputStream inputStream, String originalName, String namespace);

    /**
     * 将临时文件移动到永久位置。
     * @param tempKey storeTemp 返回的 tempKey
     * @param targetPath 目标相对路径 (相对于 storage root)
     */
    StoredFile moveToPermanent(String tempKey, Path targetPath);

    // === 处理 ===

    /**
     * 解压 zip 到目标目录。
     * 包含路径穿越检查。
     */
    void decompress(Path zipPath, Path targetDir);

    // === 读取 ===

    /**
     * 获取下载资源 (全量)。
     * 返回的 DownloadResource 需要调用方 close。
     */
    DownloadResource getDownloadResource(Path objectPath);

    /**
     * 获取支持 Range 的下载流。
     * @param start 起始字节偏移 (null = 从头)
     * @param end 结束字节偏移 (null = 到末尾)
     */
    InputStream getDownloadStream(Path objectPath, Long start, Long end);

    /**
     * 获取文件大小 (用于 Content-Length 头)。
     */
    long getFileSize(Path objectPath);

    // === 维护 ===

    /**
     * 清理过期版本目录。
     * @param gamePath 游戏目录 (相对于 storage root)
     * @param versionsToKeep 需要保留的版本号集合
     */
    void cleanOldVersions(Path gamePath, Set<String> versionsToKeep);

    // === 内嵌类型 ===

    record TempFileResult(String tempKey, Path tempPath, long sizeBytes) {}

    record StoredFile(Path permanentPath, long sizeBytes, String sha256) {}

    record DownloadResource(
            InputStream inputStream,
            long contentLength,
            String sha256,
            String contentType
    ) implements AutoCloseable {
        @Override
        public void close() throws Exception {
            inputStream.close();
        }
    }
}
