package net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 申请私有资源包上传授权命令（EDD-OSS-DSN-CR-005 §8.1.1）。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GeneratePrivatePackageUploadCmd {

    private String businessType;
    private String requestId;
    private String contentType;
    private Long sizeBytes;
    private String sha256Hex;
    private Integer ttlSeconds;

}
