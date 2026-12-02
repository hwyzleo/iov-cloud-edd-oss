package net.hwyz.iov.cloud.edd.oss.service.domain;

import net.hwyz.iov.cloud.edd.oss.service.domain.exception.VideoValidationException;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.ImageMimeType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoMimeType;
import net.hwyz.iov.cloud.edd.oss.service.domain.service.VideoValidationPolicy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 视频参数与格式策略单元测试（EDD-OSS-DSN-CR-004 §4.3）。
 *
 * @author hwyz_leo
 */
class VideoValidationPolicyTest {

    private static final String OBJECT_ID = "2d27a68e-2ee6-4a0e-a15f-fca2a451a7a3";
    private static final long MAX_SIZE = VideoValidationPolicy.DEFAULT_MAX_SIZE_BYTES;
    private static final long MAX_COVER_SIZE = VideoValidationPolicy.DEFAULT_COVER_MAX_SIZE_BYTES;

    @Test
    @DisplayName("MP4/WebM 合法申请通过校验")
    void validVideoDeclarations() {
        assertEquals(VideoMimeType.MP4,
                VideoValidationPolicy.validateGenerate("model-x-ad.mp4", "video/mp4", 314572800L, MAX_SIZE));
        assertEquals(VideoMimeType.WEBM,
                VideoValidationPolicy.validateGenerate("model-x-ad.WEBM", "video/webm", 1L, MAX_SIZE));
        assertTrue(VideoValidationPolicy.validateGenerate("a.mp4", "VIDEO/MP4", MAX_SIZE, MAX_SIZE)
                == VideoMimeType.MP4);
    }

    @Test
    @DisplayName("非法 MIME、缺失扩展名与扩展名不一致均被拒绝")
    void invalidVideoDeclarations() {
        assertEquals(VideoValidationException.Failure.UNSUPPORTED_MIME, failureOf(() ->
                VideoValidationPolicy.validateGenerate("a.mov", "video/quicktime", 1024L, MAX_SIZE)));
        assertEquals(VideoValidationException.Failure.UNSUPPORTED_MIME, failureOf(() ->
                VideoValidationPolicy.validateGenerate("a", "video/mp4", 1024L, MAX_SIZE)));
        assertEquals(VideoValidationException.Failure.MIME_EXTENSION_MISMATCH, failureOf(() ->
                VideoValidationPolicy.validateGenerate("a.webm", "video/mp4", 1024L, MAX_SIZE)));
        assertEquals(VideoValidationException.Failure.MIME_EXTENSION_MISMATCH, failureOf(() ->
                VideoValidationPolicy.validateGenerate("a.mp4.exe", "video/mp4", 1024L, MAX_SIZE)));
    }

    @Test
    @DisplayName("文件名不得包含路径分隔符、控制字符或超长")
    void invalidFilenames() {
        assertEquals(VideoValidationException.Failure.INVALID_FILENAME, failureOf(() ->
                VideoValidationPolicy.validateGenerate("../a.mp4", "video/mp4", 1024L, MAX_SIZE)));
        assertEquals(VideoValidationException.Failure.INVALID_FILENAME, failureOf(() ->
                VideoValidationPolicy.validateGenerate("a\\b.mp4", "video/mp4", 1024L, MAX_SIZE)));
        assertEquals(VideoValidationException.Failure.INVALID_FILENAME, failureOf(() ->
                VideoValidationPolicy.validateGenerate("a\u0000.mp4", "video/mp4", 1024L, MAX_SIZE)));
        assertEquals(VideoValidationException.Failure.INVALID_FILENAME, failureOf(() ->
                VideoValidationPolicy.validateGenerate("a".repeat(256) + ".mp4", "video/mp4", 1024L, MAX_SIZE)));
    }

    @Test
    @DisplayName("声明大小边界：0、负数与超限均被拒绝")
    void declaredSizeBoundaries() {
        assertEquals(VideoValidationException.Failure.INVALID_DECLARED_SIZE, failureOf(() ->
                VideoValidationPolicy.validateGenerate("a.mp4", "video/mp4", 0L, MAX_SIZE)));
        assertEquals(VideoValidationException.Failure.INVALID_DECLARED_SIZE, failureOf(() ->
                VideoValidationPolicy.validateGenerate("a.mp4", "video/mp4", -1L, MAX_SIZE)));
        assertEquals(VideoValidationException.Failure.INVALID_DECLARED_SIZE, failureOf(() ->
                VideoValidationPolicy.validateGenerate("a.mp4", "video/mp4", MAX_SIZE + 1, MAX_SIZE)));
        assertEquals(MAX_SIZE, VideoValidationPolicy.validateDeclaredSize(MAX_SIZE, MAX_SIZE));
    }

    @Test
    @DisplayName("封面合法组合：JPEG/PNG/WebP")
    void validCoverDeclarations() {
        assertEquals(ImageMimeType.IMAGE_JPEG,
                VideoValidationPolicy.validateCover("cover.jpg", "image/jpeg", 204800L, MAX_COVER_SIZE));
        assertEquals(ImageMimeType.IMAGE_JPEG,
                VideoValidationPolicy.validateCover("cover.jpeg", "image/jpeg", 1L, MAX_COVER_SIZE));
        assertEquals(ImageMimeType.IMAGE_PNG,
                VideoValidationPolicy.validateCover("cover.PNG", "image/png", 10485760L, MAX_COVER_SIZE));
        assertEquals(ImageMimeType.IMAGE_WEBP,
                VideoValidationPolicy.validateCover("cover.webp", "image/webp", 1024L, MAX_COVER_SIZE));
    }

    @Test
    @DisplayName("封面非法 MIME、扩展名不一致、超限或文件名非法均返回 COVER_INVALID")
    void invalidCoverDeclarations() {
        assertEquals(VideoValidationException.Failure.COVER_INVALID, failureOf(() ->
                VideoValidationPolicy.validateCover("cover.gif", "image/gif", 1024L, MAX_COVER_SIZE)));
        assertEquals(VideoValidationException.Failure.COVER_INVALID, failureOf(() ->
                VideoValidationPolicy.validateCover("cover.png", "image/jpeg", 1024L, MAX_COVER_SIZE)));
        assertEquals(VideoValidationException.Failure.COVER_INVALID, failureOf(() ->
                VideoValidationPolicy.validateCover("cover.jpg", "image/jpeg", MAX_COVER_SIZE + 1, MAX_COVER_SIZE)));
        assertEquals(VideoValidationException.Failure.COVER_INVALID, failureOf(() ->
                VideoValidationPolicy.validateCover("a/b.jpg", "image/jpeg", 1024L, MAX_COVER_SIZE)));
        assertEquals(VideoValidationException.Failure.COVER_INVALID, failureOf(() ->
                VideoValidationPolicy.validateCover("cover.jpg", "image/jpeg", 0L, MAX_COVER_SIZE)));
    }

    @Test
    @DisplayName("对象键仅由服务端生成，且不含原始文件名")
    void objectKeys() {
        String videoKey = VideoValidationPolicy.buildVideoObjectKey("otd-vso", OBJECT_ID, VideoMimeType.MP4);
        assertEquals("videos/otd-vso/" + OBJECT_ID + ".mp4", videoKey);
        assertFalse(videoKey.contains("model-x-ad"));
        String coverKey = VideoValidationPolicy.buildCoverObjectKey("otd-vso", OBJECT_ID,
                ImageMimeType.IMAGE_JPEG);
        assertEquals("videos/otd-vso/" + OBJECT_ID + "/cover.jpg", coverKey);
        assertEquals("videos/otd-vso/" + OBJECT_ID + ".webm",
                VideoValidationPolicy.buildVideoObjectKey("otd-vso", OBJECT_ID, VideoMimeType.WEBM));
    }

    @Test
    @DisplayName("调用方服务名必须符合 [a-z0-9][a-z0-9-]{0,63}")
    void serviceNamePattern() {
        assertEquals("otd-vso", VideoValidationPolicy.validateServiceName(" otd-vso "));
        assertEquals(VideoValidationException.Failure.INVALID_SERVICE_NAME, failureOf(() ->
                VideoValidationPolicy.validateServiceName(null)));
        assertEquals(VideoValidationException.Failure.INVALID_SERVICE_NAME, failureOf(() ->
                VideoValidationPolicy.validateServiceName("OTD-VSO")));
        assertEquals(VideoValidationException.Failure.INVALID_SERVICE_NAME, failureOf(() ->
                VideoValidationPolicy.validateServiceName("-otd")));
        assertEquals(VideoValidationException.Failure.INVALID_SERVICE_NAME, failureOf(() ->
                VideoValidationPolicy.validateServiceName("a".repeat(65))));
    }

    @Test
    @DisplayName("HEAD 实际视频大小与 MIME 必须合法且与声明一致")
    void actualVideoValidation() {
        assertEquals(VideoMimeType.MP4, VideoValidationPolicy.validateActualContentType(VideoMimeType.MP4,
                "video/mp4"));
        assertEquals(VideoValidationException.Failure.ACTUAL_MIME_INVALID, failureOf(() ->
                VideoValidationPolicy.validateActualContentType(VideoMimeType.MP4, "application/octet-stream")));
        assertEquals(VideoValidationException.Failure.ACTUAL_MIME_INVALID, failureOf(() ->
                VideoValidationPolicy.validateActualContentType(VideoMimeType.MP4, "video/webm")));
        assertEquals(VideoValidationException.Failure.ACTUAL_SIZE_INVALID,
                failureOf(() -> VideoValidationPolicy.validateActualSize(0L, MAX_SIZE)));
        assertEquals(VideoValidationException.Failure.ACTUAL_SIZE_INVALID,
                failureOf(() -> VideoValidationPolicy.validateActualSize(MAX_SIZE + 1, MAX_SIZE)));
        VideoValidationPolicy.validateActualSize(MAX_SIZE, MAX_SIZE);
    }

    @Test
    @DisplayName("HEAD 实际封面 MIME/大小必须合法且与声明一致")
    void actualCoverValidation() {
        assertEquals(ImageMimeType.IMAGE_JPEG, VideoValidationPolicy.validateActualCover(ImageMimeType.IMAGE_JPEG,
                "image/jpeg", 1024L, MAX_COVER_SIZE));
        assertEquals(VideoValidationException.Failure.ACTUAL_COVER_INVALID, failureOf(() ->
                VideoValidationPolicy.validateActualCover(ImageMimeType.IMAGE_JPEG, "image/png", 1024L,
                        MAX_COVER_SIZE)));
        assertEquals(VideoValidationException.Failure.ACTUAL_COVER_INVALID, failureOf(() ->
                VideoValidationPolicy.validateActualCover(ImageMimeType.IMAGE_JPEG, "application/octet-stream",
                        1024L, MAX_COVER_SIZE)));
        assertEquals(VideoValidationException.Failure.ACTUAL_COVER_INVALID, failureOf(() ->
                VideoValidationPolicy.validateActualCover(ImageMimeType.IMAGE_JPEG, "image/jpeg",
                        MAX_COVER_SIZE + 1, MAX_COVER_SIZE)));
        assertEquals(VideoValidationException.Failure.ACTUAL_COVER_INVALID, failureOf(() ->
                VideoValidationPolicy.validateActualCover(null, "image/jpeg", 1024L, MAX_COVER_SIZE)));
    }

    private static VideoValidationException.Failure failureOf(org.junit.jupiter.api.function.Executable executable) {
        return assertThrows(VideoValidationException.class, executable).getFailure();
    }

}
