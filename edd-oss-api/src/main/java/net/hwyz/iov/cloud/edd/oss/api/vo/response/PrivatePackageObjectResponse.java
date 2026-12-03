package net.hwyz.iov.cloud.edd.oss.api.vo.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 私有资源包登记事实（EDD-OSS-DSN-CR-005 §8.1.2、§8.2）。
 * <p>
 * sizeBytes/sha256Hex 为授权声明，actualSizeBytes/actualSha256Hex 为 HEAD 观察值；
 * 不返回 ZIP 正文、预签名上传地址或任何长期 URL。Service 通道不返回 deleteTime/deleteBy。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PrivatePackageObjectResponse {

    private String objectId;
    private String businessType;
    private String callerService;
    private String requestId;
    private String objectKey;
    private String contentType;
    private Long sizeBytes;
    private Long actualSizeBytes;
    private String sha256Hex;
    private String actualSha256Hex;
    private String etag;
    private String status;
    private String failureReason;
    private Long authorizedAt;
    private Long uploadedAt;
    private Long expiresAt;
    private Long receivedAt;
    /**
     * 管理端删除时间，仅 MPT 通道返回
     */
    private Long deleteTime;
    /**
     * 管理端删除操作人，仅 MPT 通道返回
     */
    private String deleteBy;

}
