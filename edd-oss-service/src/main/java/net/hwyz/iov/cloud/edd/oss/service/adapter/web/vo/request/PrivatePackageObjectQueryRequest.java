package net.hwyz.iov.cloud.edd.oss.service.adapter.web.vo.request;

import lombok.Data;

/**
 * MPT 私有资源包查询请求（EDD-OSS-DSN-CR-005 §8.2）。
 *
 * @author hwyz_leo
 */
@Data
public class PrivatePackageObjectQueryRequest {

    private Integer pageNum;
    private Integer pageSize;
    private String callerService;
    private String businessType;
    private String status;
    private String objectKey;
    private String requestId;
    private Long authorizedBeginTime;
    private Long authorizedEndTime;

}
