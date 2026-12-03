package net.hwyz.iov.cloud.edd.oss.service.application.dto.result;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * 私有资源包短期下载地址结果（EDD-OSS-DSN-CR-005 §8.1.4）。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PrivatePackageDownloadUrlResult {

    private String objectId;
    private String downloadUrl;
    private Instant expiresAt;

}
