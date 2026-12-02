package net.hwyz.iov.cloud.edd.oss.service.domain.model.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * 允许的视频 MIME 类型与扩展名（EDD-OSS-DSN-CR-004 §4.3）。
 * <p>
 * 本期仅支持 MP4（video/mp4）与 WebM（video/webm）；不复用图片 MIME 白名单。
 *
 * @author hwyz_leo
 */
@Getter
@AllArgsConstructor
public enum VideoMimeType {

    /**
     * MP4 视频
     */
    MP4("video/mp4", "mp4", Set.of("mp4")),
    /**
     * WebM 视频
     */
    WEBM("video/webm", "webm", Set.of("webm"));

    private final String value;
    private final String canonicalExtension;
    private final Set<String> supportedExtensions;

    /**
     * 按声明 MIME 精确匹配（去首尾空格并转小写后比较）。
     *
     * @param raw 声明 MIME
     * @return 匹配结果
     */
    public static Optional<VideoMimeType> fromDeclared(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(item -> item.value.equals(normalized)).findFirst();
    }

    /**
     * 判断扩展名（不含点，忽略大小写）是否属于当前 MIME。
     *
     * @param extension 扩展名
     * @return 是否支持
     */
    public boolean supportsExtension(String extension) {
        return extension != null && supportedExtensions.contains(extension.toLowerCase(Locale.ROOT));
    }

}
