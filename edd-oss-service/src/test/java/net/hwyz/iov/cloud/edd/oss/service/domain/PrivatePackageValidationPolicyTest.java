package net.hwyz.iov.cloud.edd.oss.service.domain;

import net.hwyz.iov.cloud.edd.oss.service.domain.exception.PrivatePackageValidationException;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageBusinessType;
import net.hwyz.iov.cloud.edd.oss.service.domain.service.PrivatePackageValidationPolicy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 私有资源包参数与对象键策略单元测试（EDD-OSS-DSN-CR-005 §4.3）。
 *
 * @author hwyz_leo
 */
class PrivatePackageValidationPolicyTest {

    private static final List<String> BUSINESS_TYPES = List.of("MDM_VEHICLE_BODY_PACKAGE");
    private static final List<String> CONTENT_TYPES = List.of("application/zip");

    @Test
    @DisplayName("businessType 必须精确命中白名单，不再接受其他业务类型")
    void businessTypeWhiteList() {
        assertEquals(PrivatePackageBusinessType.MDM_VEHICLE_BODY_PACKAGE,
                PrivatePackageValidationPolicy.validateBusinessType("MDM_VEHICLE_BODY_PACKAGE", BUSINESS_TYPES));
        assertThrows(PrivatePackageValidationException.class,
                () -> PrivatePackageValidationPolicy.validateBusinessType("mdm_vehicle_body_package", BUSINESS_TYPES));
        assertThrows(PrivatePackageValidationException.class,
                () -> PrivatePackageValidationPolicy.validateBusinessType("OTA_UPGRADE_LOG", BUSINESS_TYPES));
        assertThrows(PrivatePackageValidationException.class,
                () -> PrivatePackageValidationPolicy.validateBusinessType("MDM_VEHICLE_BODY_PACKAGE",
                        List.of("OTHER_TYPE")));
    }

    @Test
    @DisplayName("contentType 白名单：本期仅 application/zip，忽略大小写与空白")
    void contentTypeWhiteList() {
        assertEquals("application/zip",
                PrivatePackageValidationPolicy.validateContentType(" Application/ZIP ", CONTENT_TYPES));
        assertThrows(PrivatePackageValidationException.class,
                () -> PrivatePackageValidationPolicy.validateContentType("application/gzip", CONTENT_TYPES));
        assertThrows(PrivatePackageValidationException.class,
                () -> PrivatePackageValidationPolicy.validateContentType("application/zip; charset=utf-8",
                        CONTENT_TYPES));
        assertThrows(PrivatePackageValidationException.class,
                () -> PrivatePackageValidationPolicy.validateContentType(" ", CONTENT_TYPES));
    }

    @Test
    @DisplayName("调用方服务名格式：小写字母数字与连字符，长度 1～64")
    void callerServiceFormat() {
        assertEquals("edd-mdm", PrivatePackageValidationPolicy.validateCallerService(" edd-mdm "));
        assertThrows(PrivatePackageValidationException.class,
                () -> PrivatePackageValidationPolicy.validateCallerService("EDD-MDM"));
        assertThrows(PrivatePackageValidationException.class,
                () -> PrivatePackageValidationPolicy.validateCallerService("-edd"));
        assertThrows(PrivatePackageValidationException.class,
                () -> PrivatePackageValidationPolicy.validateCallerService("a".repeat(65)));
    }

    @Test
    @DisplayName("requestId：去空白后 1～128 字符，禁止控制字符")
    void requestIdRules() {
        assertEquals("package-1", PrivatePackageValidationPolicy.validateRequestId(" package-1 "));
        assertThrows(PrivatePackageValidationException.class,
                () -> PrivatePackageValidationPolicy.validateRequestId("  "));
        assertThrows(PrivatePackageValidationException.class,
                () -> PrivatePackageValidationPolicy.validateRequestId("a".repeat(129)));
        assertThrows(PrivatePackageValidationException.class,
                () -> PrivatePackageValidationPolicy.validateRequestId("bad\u0001id"));
    }

    @Test
    @DisplayName("声明大小必须大于 0 且不超过上限")
    void declaredSizeRules() {
        assertEquals(1024L, PrivatePackageValidationPolicy.validateDeclaredSize(1024L, 536870912L));
        assertThrows(PrivatePackageValidationException.class,
                () -> PrivatePackageValidationPolicy.validateDeclaredSize(0L, 536870912L));
        assertThrows(PrivatePackageValidationException.class,
                () -> PrivatePackageValidationPolicy.validateDeclaredSize(536870913L, 536870912L));
        assertThrows(PrivatePackageValidationException.class,
                () -> PrivatePackageValidationPolicy.validateDeclaredSize(null, 536870912L));
    }

    @Test
    @DisplayName("SHA-256 必须为 64 位小写十六进制，允许大写自动归一")
    void sha256Rules() {
        assertEquals("a".repeat(64), PrivatePackageValidationPolicy.validateSha256("A".repeat(64)));
        assertThrows(PrivatePackageValidationException.class,
                () -> PrivatePackageValidationPolicy.validateSha256("a".repeat(63)));
        assertThrows(PrivatePackageValidationException.class,
                () -> PrivatePackageValidationPolicy.validateSha256("z".repeat(64)));
    }

    @Test
    @DisplayName("TTL 缺省取默认值，且必须大于 0 不超过上限")
    void ttlRules() {
        assertEquals(900, PrivatePackageValidationPolicy.resolveTtlSeconds(null, 900L, 3600L));
        assertEquals(3600, PrivatePackageValidationPolicy.resolveTtlSeconds(3600, 900L, 3600L));
        assertThrows(PrivatePackageValidationException.class,
                () -> PrivatePackageValidationPolicy.resolveTtlSeconds(0, 900L, 3600L));
        assertThrows(PrivatePackageValidationException.class,
                () -> PrivatePackageValidationPolicy.resolveTtlSeconds(3601, 900L, 3600L));
    }

    @Test
    @DisplayName("对象键只由服务端生成：packages/{caller}/{businessType}/{yyyyMMdd}/{objectId}")
    void objectKeyFormat() {
        String objectId = "2d27a68e-2ee6-4a0e-a15f-fca2a451a7a3";
        String key = PrivatePackageValidationPolicy.buildObjectKey("packages", "edd-mdm",
                PrivatePackageBusinessType.MDM_VEHICLE_BODY_PACKAGE,
                Instant.parse("2026-12-03T23:30:00Z"), objectId);
        assertEquals("packages/edd-mdm/MDM_VEHICLE_BODY_PACKAGE/20261203/" + objectId, key);
        assertFalse(key.contains(".."));
        assertFalse(key.contains("\\"));
        assertFalse(key.contains("model.zip"));
    }

    @Test
    @DisplayName("非法 key 前缀或非 UUID objectId 被拒绝，防止路径穿越")
    void objectKeyRejectsUnsafeInput() {
        String objectId = "2d27a68e-2ee6-4a0e-a15f-fca2a451a7a3";
        assertThrows(IllegalArgumentException.class, () -> PrivatePackageValidationPolicy.buildObjectKey("../evil",
                "edd-mdm", PrivatePackageBusinessType.MDM_VEHICLE_BODY_PACKAGE, Instant.now(), objectId));
        assertThrows(IllegalArgumentException.class, () -> PrivatePackageValidationPolicy.buildObjectKey("packages",
                "edd-mdm", PrivatePackageBusinessType.MDM_VEHICLE_BODY_PACKAGE, Instant.now(), "../escape"));
        assertThrows(net.hwyz.iov.cloud.edd.oss.service.domain.exception.PrivatePackageValidationException.class,
                () -> PrivatePackageValidationPolicy.buildObjectKey("packages", "EDD-MDM",
                        PrivatePackageBusinessType.MDM_VEHICLE_BODY_PACKAGE, Instant.now(), objectId));
    }

    @Test
    @DisplayName("key 前缀合法格式校验")
    void keyPrefixRules() {
        assertEquals("packages", PrivatePackageValidationPolicy.validateKeyPrefix(" packages "));
        assertTrue(PrivatePackageValidationPolicy.validateKeyPrefix("packages".replace('s', 's'))
                .matches("[a-z0-9][a-z0-9-]{0,31}"));
        assertThrows(IllegalArgumentException.class,
                () -> PrivatePackageValidationPolicy.validateKeyPrefix("Packages"));
        assertThrows(IllegalArgumentException.class,
                () -> PrivatePackageValidationPolicy.validateKeyPrefix("pack ages"));
    }

}
