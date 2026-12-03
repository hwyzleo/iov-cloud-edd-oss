package net.hwyz.iov.cloud.edd.oss.api;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import net.hwyz.iov.cloud.edd.oss.api.fallback.PrivatePackageServiceFallbackFactory;
import net.hwyz.iov.cloud.edd.oss.api.service.PrivatePackageService;
import net.hwyz.iov.cloud.edd.oss.api.vo.request.GeneratePrivatePackageUploadRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * PrivatePackage API 契约测试（EDD-OSS-DSN-CR-005 §8、§12）。
 *
 * @author hwyz_leo
 */
class PrivatePackageServiceContractTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        validatorFactory.close();
    }

    @Test
    @DisplayName("Feign 客户端契约：服务名、路径、contextId 与降级工厂固定")
    void feignClientContract() {
        org.springframework.cloud.openfeign.FeignClient feignClient =
                org.springframework.core.annotation.AnnotatedElementUtils
                        .getMergedAnnotation(PrivatePackageService.class,
                                org.springframework.cloud.openfeign.FeignClient.class);
        assertNotNull(feignClient);
        assertEquals(net.hwyz.iov.cloud.framework.common.constant.ServiceNameConstants.EDD_OSS,
                feignClient.name());
        assertEquals("privatePackageService", feignClient.contextId());
        assertEquals("/api/service/private-package/v1", feignClient.path());
        assertEquals(PrivatePackageServiceFallbackFactory.class, feignClient.fallbackFactory());
    }

    @Test
    @DisplayName("降级必须 fail-closed：不得返回伪造 objectId、URL 或 UPLOADED")
    void fallbackMustFailClosed() {
        PrivatePackageService fallback = new PrivatePackageServiceFallbackFactory().create(
                new IllegalStateException("boom"));
        assertThrows(IllegalStateException.class, () -> fallback.generateUpload(validRequest()));
        assertThrows(IllegalStateException.class, () -> fallback.getObject("object-id"));
        assertThrows(IllegalStateException.class, () -> fallback.completeUpload("object-id"));
        assertThrows(IllegalStateException.class, () -> fallback.generateDownloadUrl("object-id"));
        assertThrows(IllegalStateException.class,
                () -> fallback.listObjects(null, null, null, null, null, null));
    }

    @Test
    @DisplayName("合法私有包申请通过 Bean Validation")
    void validRequestPassesValidation() {
        assertTrue(validator.validate(validRequest()).isEmpty());
    }

    @Test
    @DisplayName("必填字段缺失被拒绝")
    void requiredFieldsAreRejected() {
        GeneratePrivatePackageUploadRequest request = validRequest();
        request.setBusinessType(null);
        request.setRequestId(null);
        request.setContentType(null);
        request.setSizeBytes(null);
        request.setSha256Hex(null);
        Set<ConstraintViolation<GeneratePrivatePackageUploadRequest>> violations = validator.validate(request);
        assertEquals(5, violations.size());
    }

    @Test
    @DisplayName("sha256Hex 必须为 64 位小写十六进制")
    void sha256Format() {
        GeneratePrivatePackageUploadRequest request = validRequest();
        request.setSha256Hex("A".repeat(64));
        assertFalse(validator.validate(request).isEmpty());
        request.setSha256Hex("a".repeat(63));
        assertFalse(validator.validate(request).isEmpty());
        request.setSha256Hex("a".repeat(64));
        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    @DisplayName("sizeBytes 必须大于 0，ttlSeconds 必须大于 0")
    void numericBoundaries() {
        GeneratePrivatePackageUploadRequest request = validRequest();
        request.setSizeBytes(0L);
        assertFalse(validator.validate(request).isEmpty());
        request.setSizeBytes(1L);
        assertTrue(validator.validate(request).isEmpty());
        request.setTtlSeconds(0);
        assertFalse(validator.validate(request).isEmpty());
        request.setTtlSeconds(900);
        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    @DisplayName("requestId 长度边界为 1～128")
    void requestIdLengthBoundary() {
        GeneratePrivatePackageUploadRequest request = validRequest();
        request.setRequestId("a".repeat(129));
        assertFalse(validator.validate(request).isEmpty());
        request.setRequestId("a".repeat(128));
        assertTrue(validator.validate(request).isEmpty());
    }

    private GeneratePrivatePackageUploadRequest validRequest() {
        return GeneratePrivatePackageUploadRequest.builder()
                .businessType("MDM_VEHICLE_BODY_PACKAGE")
                .requestId("package-1")
                .contentType("application/zip")
                .sizeBytes(1048576L)
                .sha256Hex("a".repeat(64))
                .ttlSeconds(900)
                .build();
    }

}
