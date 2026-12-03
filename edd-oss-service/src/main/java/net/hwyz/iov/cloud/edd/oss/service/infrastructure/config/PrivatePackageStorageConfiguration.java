package net.hwyz.iov.cloud.edd.oss.service.infrastructure.config;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.edd.oss.service.domain.service.PrivatePackageValidationPolicy;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 私有资源包基础设施配置（EDD-OSS-DSN-CR-005 §7.2、§9.3）。
 * <p>
 * 启动时强制校验私有 Bucket 与图片/日志 Bucket 隔离、TTL 与扫描参数合法；
 * 同时启用过期扫描定时任务。
 *
 * @author hwyz_leo
 */
@Slf4j
@Configuration
@EnableScheduling
@RequiredArgsConstructor
public class PrivatePackageStorageConfiguration {

    private final PrivatePackageProperties privatePackageProperties;
    private final CosProperties cosProperties;
    private final LogProperties logProperties;

    /**
     * 启动校验：私有 Bucket 必填且与图片/日志 Bucket 隔离，白名单与 TTL 必须合法。
     */
    @PostConstruct
    public void validate() {
        String bucket = privatePackageProperties.getBucket();
        if (bucket == null || bucket.isBlank()) {
            throw new IllegalStateException("oss.private-package.bucket is required");
        }
        if (bucket.equals(cosProperties.getBucket())) {
            throw new IllegalStateException("oss.private-package.bucket must not equal the image bucket "
                    + "oss.storage.cos.bucket");
        }
        if (bucket.equals(logProperties.getBucket())) {
            throw new IllegalStateException("oss.private-package.bucket must not equal the log bucket oss.log.bucket");
        }
        PrivatePackageValidationPolicy.validateKeyPrefix(privatePackageProperties.getKeyPrefix());
        if (privatePackageProperties.getAllowedBusinessTypes() == null
                || privatePackageProperties.getAllowedBusinessTypes().isEmpty()) {
            throw new IllegalStateException("oss.private-package.allowed-business-types must not be empty");
        }
        if (privatePackageProperties.getAllowedContentTypes() == null
                || privatePackageProperties.getAllowedContentTypes().isEmpty()) {
            throw new IllegalStateException("oss.private-package.allowed-content-types must not be empty");
        }
        if (privatePackageProperties.getUploadExpirationSeconds()
                > privatePackageProperties.getMaxUploadExpirationSeconds()) {
            throw new IllegalStateException("oss.private-package.upload-expiration-seconds must not exceed "
                    + "max-upload-expiration-seconds");
        }
        if (privatePackageProperties.getExpirationScanBatchSize() <= 0) {
            throw new IllegalStateException(
                    "oss.private-package.expiration-scan-batch-size must be greater than 0");
        }
        log.info("私有资源包存储配置校验通过，私有 Bucket 已与图片/日志 Bucket 隔离");
    }

}
