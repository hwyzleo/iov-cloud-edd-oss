package net.hwyz.iov.cloud.edd.oss.api.vo.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 视频上传授权响应（EDD-OSS-DSN-CR-004 §8.1.1）。
 * <p>
 * {@code uploadMode} 本期固定 {@code PUT}，为后续分片上传预留扩展位。
 * 不返回 SecretId、SecretKey、长期凭证或永久权威 URL。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VideoUploadResponse {

    /**
     * 对象标识
     */
    private String objectId;
    /**
     * 服务端生成的视频对象键
     */
    private String objectKey;
    /**
     * 视频预签名 PUT 地址
     */
    private String uploadUrl;
    /**
     * 可选封面上传参数；无封面时为 null
     */
    private VideoCoverUploadResponse cover;
    /**
     * 上传模式，本期固定 PUT
     */
    private String uploadMode;
    /**
     * 上传凭证过期时间，epoch milliseconds
     */
    private Long expiresAt;
    /**
     * 当前生效单视频上限
     */
    private Long maxSizeBytes;

}
