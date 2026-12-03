package net.hwyz.iov.cloud.edd.oss.service.application.dto.query;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * 私有资源包查询条件（EDD-OSS-DSN-CR-005 §8.1.5、§8.2）。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PrivatePackageQuery {

    /**
     * 调用方归属；Service 通道由服务端强制注入
     */
    private String callerService;
    private String businessType;
    private String status;
    private String objectKey;
    private String requestId;
    private Instant beginTime;
    private Instant endTime;

}
