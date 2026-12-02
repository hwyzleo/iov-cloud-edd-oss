package net.hwyz.iov.cloud.edd.oss.api.vo.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 视频对象事实（EDD-OSS-DSN-CR-004 §8.1.2、§8.2）。
 * <p>
 * {@code accessUrl}/{@code coverAccessUrl} 不落库，仅在对象 UPLOADED 时由公开读地址计算；
 * Service API 不暴露后台审计字段与封面维护字段。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VideoObjectResponse {

    private String objectId;
    private String serviceName;
    private String originalFilename;
    private String objectKey;
    private String provider;
    private String region;
    private String bucketName;
    private String permission;
    private String declaredContentType;
    private Long declaredSize;
    private String actualContentType;
    private Long actualSize;
    private String etag;
    private String accessUrl;
    private String coverObjectKey;
    private String coverContentType;
    private Long coverSize;
    private String coverEtag;
    private String coverAccessUrl;
    private String status;
    private Long expireTime;
    private Long uploadTime;
    private Long deleteTime;
    private String deleteBy;
    private String createBy;
    private Long createTime;
    private String modifyBy;
    private Long modifyTime;

}
