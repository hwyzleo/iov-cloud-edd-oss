package net.hwyz.iov.cloud.edd.oss.service.domain.service;

import net.hwyz.iov.cloud.edd.oss.service.domain.exception.VideoValidationException;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.ImageMimeType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoMimeType;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * 视频参数与格式策略（EDD-OSS-DSN-CR-004 §4.3）。
 * <p>
 * 只校验元数据，不读取、不解码视频字节；封面复用既有图片 MIME 白名单
 * （{@link ImageMimeType}），不新增独立封面聚合。
 *
 * @author hwyz_leo
 */
public final class VideoValidationPolicy {

    /**
     * 视频对象键前缀
     */
    public static final String OBJECT_KEY_PREFIX = "videos/";
    /**
     * 封面对象键中的固定文件名
     */
    public static final String COVER_OBJECT_NAME = "cover";
    /**
     * 调用方服务名格式
     */
    public static final Pattern SERVICE_NAME_PATTERN = Pattern.compile("[a-z0-9][a-z0-9-]{0,63}");
    /**
     * 原始文件名最大长度
     */
    public static final int MAX_FILENAME_LENGTH = 255;
    /**
     * 单视频默认最大字节数（500 MiB）
     */
    public static final long DEFAULT_MAX_SIZE_BYTES = 524288000L;
    /**
     * 封面默认最大字节数（10 MiB）
     */
    public static final long DEFAULT_COVER_MAX_SIZE_BYTES = 10485760L;

    private VideoValidationPolicy() {
    }

    /**
     * 校验并规范化调用方服务名。
     *
     * @param serviceName 调用方服务名
     * @return 规范化后的服务名
     */
    public static String validateServiceName(String serviceName) {
        if (serviceName == null) {
            throw new VideoValidationException(VideoValidationException.Failure.INVALID_SERVICE_NAME,
                    "caller service is missing");
        }
        String normalized = serviceName.strip();
        if (!SERVICE_NAME_PATTERN.matcher(normalized).matches()) {
            throw new VideoValidationException(VideoValidationException.Failure.INVALID_SERVICE_NAME,
                    "invalid caller service name");
        }
        return normalized;
    }

    /**
     * 校验原始文件名：1～255 字符，禁止路径分隔符、NUL 与控制字符。
     *
     * @param originalFilename 原始文件名
     * @return 原始文件名
     */
    public static String validateOriginalFilename(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()
                || originalFilename.length() > MAX_FILENAME_LENGTH) {
            throw new VideoValidationException(VideoValidationException.Failure.INVALID_FILENAME,
                    "invalid original filename");
        }
        for (int index = 0; index < originalFilename.length(); index++) {
            char current = originalFilename.charAt(index);
            if (current == '/' || current == '\\' || current < 0x20 || current == 0x7F) {
                throw new VideoValidationException(VideoValidationException.Failure.INVALID_FILENAME,
                        "invalid original filename");
            }
        }
        return originalFilename;
    }

    /**
     * 解析声明的视频 MIME。
     *
     * @param contentType 声明值
     * @return 视频 MIME
     */
    public static VideoMimeType validateContentType(String contentType) {
        return VideoMimeType.fromDeclared(contentType)
                .orElseThrow(() -> new VideoValidationException(VideoValidationException.Failure.UNSUPPORTED_MIME,
                        "unsupported video content type"));
    }

    /**
     * 校验声明大小：大于 0 且不超过配置上限。
     *
     * @param sizeBytes    声明字节数
     * @param maxSizeBytes 配置上限
     * @return 声明字节数
     */
    public static long validateDeclaredSize(Long sizeBytes, long maxSizeBytes) {
        if (sizeBytes == null || sizeBytes <= 0 || sizeBytes > maxSizeBytes) {
            throw new VideoValidationException(VideoValidationException.Failure.INVALID_DECLARED_SIZE,
                    "declared video size is out of range");
        }
        return sizeBytes;
    }

    /**
     * 校验视频上传申请并解析声明 MIME。
     *
     * @param originalFilename 原始文件名
     * @param contentType      声明 MIME
     * @param declaredSize     声明大小
     * @param maxSizeBytes     视频最大字节数
     * @return 解析后的视频 MIME
     */
    public static VideoMimeType validateGenerate(String originalFilename, String contentType, Long declaredSize,
                                                 long maxSizeBytes) {
        validateOriginalFilename(originalFilename);
        VideoMimeType mimeType = validateContentType(contentType);
        String extension = extensionOf(originalFilename)
                .orElseThrow(() -> new VideoValidationException(VideoValidationException.Failure.UNSUPPORTED_MIME,
                        "video file extension is missing"));
        if (!mimeType.supportsExtension(extension)) {
            throw new VideoValidationException(VideoValidationException.Failure.MIME_EXTENSION_MISMATCH,
                    "video file extension does not match declared content type");
        }
        validateDeclaredSize(declaredSize, maxSizeBytes);
        return mimeType;
    }

    /**
     * 校验可选封面声明：JPEG/PNG/WebP，扩展名一致且不超过封面上限。
     *
     * @param originalFilename 封面原始文件名
     * @param contentType      封面声明 MIME
     * @param declaredSize     封面声明大小
     * @param coverMaxSizeBytes 封面最大字节数
     * @return 解析后的封面 MIME
     */
    public static ImageMimeType validateCover(String originalFilename, String contentType, Long declaredSize,
                                              long coverMaxSizeBytes) {
        if (originalFilename == null || originalFilename.isBlank()
                || originalFilename.length() > MAX_FILENAME_LENGTH) {
            throw new VideoValidationException(VideoValidationException.Failure.COVER_INVALID,
                    "invalid cover original filename");
        }
        for (int index = 0; index < originalFilename.length(); index++) {
            char current = originalFilename.charAt(index);
            if (current == '/' || current == '\\' || current < 0x20 || current == 0x7F) {
                throw new VideoValidationException(VideoValidationException.Failure.COVER_INVALID,
                        "invalid cover original filename");
            }
        }
        ImageMimeType coverMimeType = ImageMimeType.fromDeclared(contentType)
                .orElseThrow(() -> new VideoValidationException(VideoValidationException.Failure.COVER_INVALID,
                        "unsupported cover content type"));
        String extension = extensionOf(originalFilename)
                .orElseThrow(() -> new VideoValidationException(VideoValidationException.Failure.COVER_INVALID,
                        "cover file extension is missing"));
        if (!coverMimeType.supportsExtension(extension)) {
            throw new VideoValidationException(VideoValidationException.Failure.COVER_INVALID,
                    "cover file extension does not match declared content type");
        }
        if (declaredSize == null || declaredSize <= 0 || declaredSize > coverMaxSizeBytes) {
            throw new VideoValidationException(VideoValidationException.Failure.COVER_INVALID,
                    "declared cover size is out of range");
        }
        return coverMimeType;
    }

    /**
     * 校验 HEAD 实际视频大小：大于 0 且不超过配置上限。
     *
     * @param actualSize   实际大小
     * @param maxSizeBytes 配置上限
     */
    public static void validateActualSize(long actualSize, long maxSizeBytes) {
        if (actualSize <= 0 || actualSize > maxSizeBytes) {
            throw new VideoValidationException(VideoValidationException.Failure.ACTUAL_SIZE_INVALID,
                    "actual video size is out of range");
        }
    }

    /**
     * 校验 HEAD 实际视频 MIME：必须受支持且与声明一致。
     *
     * @param declaredContentType 声明 MIME
     * @param actualContentType   实际 MIME
     * @return 实际视频 MIME
     */
    public static VideoMimeType validateActualContentType(VideoMimeType declaredContentType,
                                                          String actualContentType) {
        VideoMimeType actualMimeType = VideoMimeType.fromDeclared(actualContentType)
                .orElseThrow(() -> new VideoValidationException(VideoValidationException.Failure.ACTUAL_MIME_INVALID,
                        "actual video content type is not supported"));
        if (actualMimeType != declaredContentType) {
            throw new VideoValidationException(VideoValidationException.Failure.ACTUAL_MIME_INVALID,
                    "actual video content type does not match declared content type");
        }
        return actualMimeType;
    }

    /**
     * 校验 HEAD 实际封面元数据：必须存在、受支持、与声明一致且在封面上限内。
     *
     * @param declaredCoverType 声明封面 MIME
     * @param actualContentType 实际封面 MIME
     * @param actualSize        实际封面大小
     * @param coverMaxSizeBytes 封面最大字节数
     * @return 实际封面 MIME
     */
    public static ImageMimeType validateActualCover(ImageMimeType declaredCoverType, String actualContentType,
                                                    long actualSize, long coverMaxSizeBytes) {
        if (declaredCoverType == null) {
            throw new VideoValidationException(VideoValidationException.Failure.ACTUAL_COVER_INVALID,
                    "cover is not declared");
        }
        ImageMimeType actualMimeType = ImageMimeType.fromDeclared(actualContentType)
                .orElseThrow(() -> new VideoValidationException(
                        VideoValidationException.Failure.ACTUAL_COVER_INVALID,
                        "actual cover content type is not supported"));
        if (actualMimeType != declaredCoverType) {
            throw new VideoValidationException(VideoValidationException.Failure.ACTUAL_COVER_INVALID,
                    "actual cover content type does not match declared cover");
        }
        if (actualSize <= 0 || actualSize > coverMaxSizeBytes) {
            throw new VideoValidationException(VideoValidationException.Failure.ACTUAL_COVER_INVALID,
                    "actual cover size is out of range");
        }
        return actualMimeType;
    }

    /**
     * 生成视频对象键：videos/{serviceName}/{objectId}.{ext}。
     *
     * @param serviceName 调用方服务名
     * @param objectId    对象标识（UUID）
     * @param mimeType    已验证的视频 MIME
     * @return 视频对象键
     */
    public static String buildVideoObjectKey(String serviceName, String objectId, VideoMimeType mimeType) {
        validateServiceName(serviceName);
        if (objectId == null || objectId.isBlank() || mimeType == null) {
            throw new IllegalArgumentException("objectId and video mime type are required to build video object key");
        }
        return OBJECT_KEY_PREFIX + serviceName + "/" + objectId + "." + mimeType.getCanonicalExtension();
    }

    /**
     * 生成封面对象键：videos/{serviceName}/{objectId}/cover.{coverExt}。
     *
     * @param serviceName 调用方服务名
     * @param objectId    视频对象标识（UUID）
     * @param coverType   已验证的封面 MIME
     * @return 封面对象键
     */
    public static String buildCoverObjectKey(String serviceName, String objectId, ImageMimeType coverType) {
        validateServiceName(serviceName);
        if (objectId == null || objectId.isBlank() || coverType == null) {
            throw new IllegalArgumentException("objectId and cover mime type are required to build cover object key");
        }
        return OBJECT_KEY_PREFIX + serviceName + "/" + objectId + "/" + COVER_OBJECT_NAME + "."
                + coverType.getCanonicalExtension();
    }

    private static Optional<String> extensionOf(String originalFilename) {
        int dotIndex = originalFilename.lastIndexOf('.');
        if (dotIndex <= 0 || dotIndex == originalFilename.length() - 1) {
            return Optional.empty();
        }
        return Optional.of(originalFilename.substring(dotIndex + 1).toLowerCase(Locale.ROOT));
    }

}
