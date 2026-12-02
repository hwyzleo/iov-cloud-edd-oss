package net.hwyz.iov.cloud.edd.oss.api.vo.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 可选视频封面申请声明（EDD-OSS-DSN-CR-004 §8.1.1）。
 * <p>
 * 封面仅允许 JPEG/PNG/WebP 且不超过服务端配置上限；最终以 complete HEAD 核验为准。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VideoCoverUploadRequest {

    /**
     * 封面原始文件名；1～255 字符，不进入对象键
     */
    @NotBlank(message = "cover.originalFilename must not be blank")
    @Size(max = 255, message = "cover.originalFilename length must not exceed 255")
    private String originalFilename;

    /**
     * 封面声明 MIME，仅接受 JPEG/PNG/WebP
     */
    @NotBlank(message = "cover.contentType must not be blank")
    private String contentType;

    /**
     * 封面声明字节数，大于 0 且不超过服务端封面配置上限
     */
    @NotNull(message = "cover.size must not be null")
    @Min(value = 1, message = "cover.size must be greater than 0")
    private Long size;

}
