package net.hwyz.iov.cloud.edd.oss.service.infrastructure.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * 视频对象存储配置（EDD-OSS-DSN-CR-004 §7.2）。
 * <p>
 * 视频复用图片公有读 Bucket（{@code oss.storage.cos.bucket}）；region 与 Secret
 * 复用 {@code oss.storage.cos.*}，不新增独立视频 Bucket 或密钥。
 *
 * @author hwyz_leo
 */
@Data
@Validated
@Component
@ConfigurationProperties(prefix = "oss.video")
public class VideoProperties {

    /**
     * 预签名上传凭证有效期（秒）
     */
    @NotNull
    @Min(1)
    private Long uploadExpirationSeconds = 900L;
    /**
     * 单视频最大字节数，默认 500 MiB
     */
    @NotNull
    @Min(1)
    private Long maxSizeBytes = 524288000L;
    /**
     * 封面最大字节数，默认 10 MiB
     */
    @NotNull
    @Min(1)
    private Long coverMaxSizeBytes = 10485760L;

}
