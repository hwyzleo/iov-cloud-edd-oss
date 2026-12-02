package net.hwyz.iov.cloud.edd.oss.api.vo.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 申请视频对象上传授权请求（EDD-OSS-DSN-CR-004 §8.1.1）。
 * <p>
 * 不接收 serviceName、objectKey、objectId；归属与对象键由服务端生成。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GenerateVideoUploadRequest {

    /**
     * 原始文件名；1～255 字符，不进入对象键
     */
    @NotBlank(message = "originalFilename must not be blank")
    @Size(max = 255, message = "originalFilename length must not exceed 255")
    private String originalFilename;

    /**
     * 声明 MIME，仅接受 video/mp4、video/webm
     */
    @NotBlank(message = "contentType must not be blank")
    private String contentType;

    /**
     * 声明字节数，大于 0 且不超过服务端配置上限
     */
    @NotNull(message = "size must not be null")
    @Min(value = 1, message = "size must be greater than 0")
    private Long size;

    /**
     * 可选封面声明；为 null 表示无封面
     */
    @Valid
    private VideoCoverUploadRequest cover;

}
