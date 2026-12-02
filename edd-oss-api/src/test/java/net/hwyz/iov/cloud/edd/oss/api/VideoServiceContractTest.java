package net.hwyz.iov.cloud.edd.oss.api;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import net.hwyz.iov.cloud.edd.oss.api.fallback.VideoServiceFallbackFactory;
import net.hwyz.iov.cloud.edd.oss.api.service.VideoService;
import net.hwyz.iov.cloud.edd.oss.api.vo.request.GenerateVideoUploadRequest;
import net.hwyz.iov.cloud.edd.oss.api.vo.request.VideoCoverUploadRequest;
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
 * Video API 契约测试（EDD-OSS-DSN-CR-004 §8、§12）。
 *
 * @author hwyz_leo
 */
class VideoServiceContractTest {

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
                        .getMergedAnnotation(VideoService.class,
                                org.springframework.cloud.openfeign.FeignClient.class);
        assertNotNull(feignClient);
        assertEquals(net.hwyz.iov.cloud.framework.common.constant.ServiceNameConstants.EDD_OSS,
                feignClient.name());
        assertEquals("videoService", feignClient.contextId());
        assertEquals("/api/service/video/v1", feignClient.path());
        assertEquals(VideoServiceFallbackFactory.class, feignClient.fallbackFactory());
    }

    @Test
    @DisplayName("降级必须 fail-closed：不得返回伪造 objectId、URL 或 UPLOADED")
    void fallbackMustFailClosed() {
        VideoService fallback = new VideoServiceFallbackFactory().create(new IllegalStateException("boom"));
        assertThrows(IllegalStateException.class, () -> fallback.generateUpload(validRequest()));
        assertThrows(IllegalStateException.class, () -> fallback.completeUpload("object-id"));
    }

    @Test
    @DisplayName("合法视频申请（含封面）通过 Bean Validation")
    void validRequestPassesValidation() {
        assertTrue(validator.validate(validRequest()).isEmpty());
        GenerateVideoUploadRequest withoutCover = validRequest();
        withoutCover.setCover(null);
        assertTrue(validator.validate(withoutCover).isEmpty());
    }

    @Test
    @DisplayName("必填字段缺失被拒绝")
    void requiredFieldsAreRejected() {
        GenerateVideoUploadRequest request = validRequest();
        request.setOriginalFilename(null);
        request.setContentType(" ");
        request.setSize(null);
        Set<ConstraintViolation<GenerateVideoUploadRequest>> violations = validator.validate(request);
        assertEquals(3, violations.size());
    }

    @Test
    @DisplayName("文件名与大小边界")
    void lengthAndSizeBoundaries() {
        GenerateVideoUploadRequest request = validRequest();
        request.setOriginalFilename("a".repeat(256));
        assertFalse(validator.validate(request).isEmpty());
        request.setOriginalFilename("a".repeat(255) + ".mp4");
        assertFalse(validator.validate(request).isEmpty());
        request.setOriginalFilename("model-x-ad.mp4");
        request.setSize(0L);
        assertFalse(validator.validate(request).isEmpty());
        request.setSize(1L);
        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    @DisplayName("封面字段不完整被拒绝")
    void incompleteCoverIsRejected() {
        GenerateVideoUploadRequest request = validRequest();
        request.setCover(VideoCoverUploadRequest.builder().build());
        assertFalse(validator.validate(request).isEmpty());
        request.setCover(VideoCoverUploadRequest.builder()
                .originalFilename("cover.jpg").contentType("image/jpeg").size(0L).build());
        assertFalse(validator.validate(request).isEmpty());
        request.setCover(VideoCoverUploadRequest.builder()
                .originalFilename("cover.jpg").contentType("image/jpeg").size(204800L).build());
        assertTrue(validator.validate(request).isEmpty());
    }

    private GenerateVideoUploadRequest validRequest() {
        return GenerateVideoUploadRequest.builder()
                .originalFilename("model-x-ad.mp4")
                .contentType("video/mp4")
                .size(314572800L)
                .cover(VideoCoverUploadRequest.builder()
                        .originalFilename("cover.jpg")
                        .contentType("image/jpeg")
                        .size(204800L)
                        .build())
                .build();
    }

}
