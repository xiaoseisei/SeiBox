package com.seibox.seibox.store.developer;

import com.seibox.seibox.storage.StorageService;
import com.seibox.seibox.store.GamePackageValidator;
import com.seibox.seibox.store.PackageValidationException;
import com.seibox.seibox.store.developer.dto.InspectResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;

/**
 * 游戏包预检识别服务。
 *
 * <p>接收上传的 zip 包，执行快速检查和深度校验，
 * 将识别结果（manifest、校验明细）返回前端，同时创建预检会话供后续发布使用。
 *
 * <p>不写数据库，不移动文件到永久存储。文件暂存在 temp/，随会话过期自动清理。
 */
@Service
public class PackageInspectService {

    private static final Logger log = LoggerFactory.getLogger(PackageInspectService.class);

    private static final long MAX_INSPECT_SIZE = 200L * 1024 * 1024;

    private final StorageService storageService;
    private final GamePackageValidator validator;
    private final InspectSessionManager sessionManager;

    public PackageInspectService(
            StorageService storageService,
            GamePackageValidator validator,
            InspectSessionManager sessionManager
    ) {
        this.storageService = storageService;
        this.validator = validator;
        this.sessionManager = sessionManager;
    }

    /**
     * 预检识别流程：
     * 1. 暂存上传文件到 temp/
     * 2. quickCheck（大小 + zip 魔数）
     * 3. validate（深度校验，无版本检查）
     * 4. 创建预检会话
     * 5. 返回识别摘要
     */
    public InspectResponse inspect(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new PackageValidationException("EMPTY_FILE", "上传文件不能为空");
        }

        String originalFilename = getSafeOriginalFilename(file);

        try (InputStream inputStream = file.getInputStream()) {
            StorageService.TempFileResult temp = storageService.storeTemp(
                    inputStream, originalFilename, "inspect"
            );

            validator.quickCheck(temp.tempPath(), MAX_INSPECT_SIZE);

            GamePackageValidator.ValidationResult validationResult =
                    validator.validate(temp.tempPath(), null);

            log.info(
                    "预检识别通过: fileName={}, sha256={}, manifest={} v{}",
                    originalFilename, validationResult.sha256(),
                    validationResult.manifest().name(), validationResult.manifest().version()
            );

            String inspectToken = sessionManager.createSession(
                    temp.tempKey(), validationResult,
                    temp.sizeBytes(), originalFilename
            );

            // validate 通过了，所有检查项必然为 true
            var validation = new InspectResponse.ValidationDetails(
                    /* manifestFound */  true,
                    /* entryFound */     true,
                    /* shellFound */     true,
                    /* assetsResolved */ true,
                    /* checksPassed */   4,
                    /* checksTotal */    4
            );

            return new InspectResponse(
                    inspectToken,
                    originalFilename,
                    temp.sizeBytes(),
                    validationResult.sha256(),
                    validationResult.manifest(),
                    validation
            );
        } catch (PackageValidationException e) {
            throw e;
        } catch (IOException e) {
            log.error("读取上传文件失败", e);
            throw new PackageValidationException(
                    "UPLOAD_READ_FAILED", "读取上传文件失败: " + e.getMessage());
        }
    }

    private String getSafeOriginalFilename(MultipartFile file) {
        String name = file.getOriginalFilename();
        return (name == null || name.isBlank()) ? "package.zip" : name;
    }
}
