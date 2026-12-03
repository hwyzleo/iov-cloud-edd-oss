package net.hwyz.iov.cloud.edd.oss.service.application.dto.result;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * 私有资源包登记事实（EDD-OSS-DSN-CR-005 §8.1.2）。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PrivatePackageResult {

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
    private Instant authorizedAt;
    private Instant uploadedAt;
    private Instant expiresAt;
    private Instant receivedAt;
    private Instant deleteTime;
    private String deleteBy;

}
