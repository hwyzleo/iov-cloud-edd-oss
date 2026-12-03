package net.hwyz.iov.cloud.edd.oss.api.vo.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 申请私有资源包上传授权请求（EDD-OSS-DSN-CR-005 §8.1.1）。
 * <p>
 * 不接收 callerService、objectId、objectKey；归属与对象键由服务端生成，文件名不进入对象键。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GeneratePrivatePackageUploadRequest {

    /**
     * 业务类型，白名单内，本期仅 MDM_VEHICLE_BODY_PACKAGE
     */
    @NotBlank(message = "businessType must not be blank")
    private String businessType;

    /**
     * 调用方幂等键（= MDM packageId）；去首尾空白后 1～128 字符
     */
    @NotBlank(message = "requestId must not be blank")
    @Size(max = 128, message = "requestId length must not exceed 128")
    private String requestId;

    /**
     * 声明 Content-Type，本期固定 application/zip
     */
    @NotBlank(message = "contentType must not be blank")
    private String contentType;

    /**
     * 声明字节数，大于 0 且不超过服务端配置上限
     */
    @NotNull(message = "sizeBytes must not be null")
    @Min(value = 1, message = "sizeBytes must be greater than 0")
    private Long sizeBytes;

    /**
     * 声明 SHA-256，64 位小写十六进制
     */
    @NotBlank(message = "sha256Hex must not be blank")
    @Pattern(regexp = "[0-9a-f]{64}", message = "sha256Hex must be 64 lowercase hexadecimal characters")
    private String sha256Hex;

    /**
     * 上传授权 TTL 秒数；缺省 900，最大由服务端配置
     */
    @Min(value = 1, message = "ttlSeconds must be greater than 0")
    private Integer ttlSeconds;

}
