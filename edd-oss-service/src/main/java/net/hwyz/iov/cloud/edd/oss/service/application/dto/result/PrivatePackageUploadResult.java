package net.hwyz.iov.cloud.edd.oss.service.application.dto.result;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

/**
 * 私有资源包上传授权结果（EDD-OSS-DSN-CR-005 §8.1.1）。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PrivatePackageUploadResult {

    private String objectId;
    private String objectKey;
    private String uploadUrl;
    private String httpMethod;
    private Map<String, String> headers;
    private Instant expiresAt;
    private Long maxSizeBytes;

}
