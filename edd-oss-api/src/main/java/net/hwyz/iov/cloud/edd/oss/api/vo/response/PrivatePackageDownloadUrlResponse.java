package net.hwyz.iov.cloud.edd.oss.api.vo.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 私有资源包短期下载地址响应（EDD-OSS-DSN-CR-005 §8.1.4）。
 * <p>
 * 不返回 Secret、永久 URL 或上传 URL；下载地址仅在有效期内可用。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PrivatePackageDownloadUrlResponse {

    private String objectId;
    private String downloadUrl;
    private Long expiresAt;

}
