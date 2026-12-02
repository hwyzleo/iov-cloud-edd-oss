package net.hwyz.iov.cloud.edd.oss.service.application.dto.query;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * 视频对象查询条件（EDD-OSS-DSN-CR-004 §8.2）。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VideoObjectQuery {

    private String serviceName;
    private String status;
    private String contentType;
    private String objectKey;
    private String originalFilename;
    private Instant uploadBeginTime;
    private Instant uploadEndTime;

}
