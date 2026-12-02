package net.hwyz.iov.cloud.edd.oss.service.application.dto.result;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.ImageMimeType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoMimeType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoStatus;

import java.time.Instant;

/**
 * 视频对象结果（EDD-OSS-DSN-CR-004 §8.1.2、§8.2）。
 * <p>
 * {@code accessUrl}/{@code coverAccessUrl} 不落库，仅在 UPLOADED 时计算。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VideoObjectResult {

    private String objectId;
    private String serviceName;
    private String originalFilename;
    private String objectKey;
    private String provider;
    private String region;
    private String bucketName;
    private String permission;
    private VideoMimeType declaredContentType;
    private long declaredSize;
    private VideoMimeType actualContentType;
    private Long actualSize;
    private String etag;
    private String accessUrl;
    private String coverObjectKey;
    private ImageMimeType coverContentType;
    private Long coverSize;
    private String coverEtag;
    private String coverAccessUrl;
    private VideoStatus status;
    private Instant expireTime;
    private Instant uploadTime;
    private Instant deleteTime;
    private String deleteBy;
    private String createBy;
    private Instant createTime;
    private String modifyBy;
    private Instant modifyTime;

}
