package net.hwyz.iov.cloud.edd.oss.service.infrastructure;

import net.hwyz.iov.cloud.edd.oss.service.infrastructure.config.CosProperties;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.config.LogProperties;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.config.PrivatePackageProperties;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.config.PrivatePackageStorageConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 私有资源包存储配置启动校验测试（EDD-OSS-DSN-CR-005 §7.2）。
 *
 * @author hwyz_leo
 */
class PrivatePackageStorageConfigurationTest {

    private CosProperties cosProperties;
    private LogProperties logProperties;
    private PrivatePackageProperties properties;

    @BeforeEach
    void setUp() {
        cosProperties = new CosProperties();
        cosProperties.setRegion("ap-guangzhou");
        cosProperties.setBucket("iov-public-bucket");
        logProperties = new LogProperties();
        logProperties.setBucket("iov-log-bucket");
        properties = new PrivatePackageProperties();
        properties.setBucket("iov-private-package-bucket");
    }

    @Test
    @DisplayName("私有 Bucket 与图片/日志 Bucket 隔离时校验通过")
    void validConfiguration() {
        assertDoesNotThrow(() -> configuration().validate());
    }

    @Test
    @DisplayName("缺少私有 Bucket 启动失败")
    void requiresBucket() {
        properties.setBucket(" ");
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> configuration().validate());
        assertEquals("oss.private-package.bucket is required", exception.getMessage());
    }

    @Test
    @DisplayName("私有 Bucket 不得等于图片或日志 Bucket")
    void rejectsSharedBuckets() {
        properties.setBucket(cosProperties.getBucket());
        assertThrows(IllegalStateException.class, () -> configuration().validate());
        properties.setBucket(logProperties.getBucket());
        assertThrows(IllegalStateException.class, () -> configuration().validate());
    }

    @Test
    @DisplayName("TTL、白名单与扫描批量非法时启动失败")
    void rejectsInvalidBounds() {
        properties.setUploadExpirationSeconds(7200L);
        assertThrows(IllegalStateException.class, () -> configuration().validate());

        setUp();
        properties.setAllowedBusinessTypes(java.util.List.of());
        assertThrows(IllegalStateException.class, () -> configuration().validate());

        setUp();
        properties.setAllowedContentTypes(java.util.List.of());
        assertThrows(IllegalStateException.class, () -> configuration().validate());

        setUp();
        properties.setKeyPrefix("../packages");
        assertThrows(IllegalArgumentException.class, () -> configuration().validate());

        setUp();
        properties.setExpirationScanBatchSize(0);
        assertThrows(IllegalStateException.class, () -> configuration().validate());
    }

    private PrivatePackageStorageConfiguration configuration() {
        return new PrivatePackageStorageConfiguration(properties, cosProperties, logProperties);
    }

}
