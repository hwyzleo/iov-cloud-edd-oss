package net.hwyz.iov.cloud.edd.oss.service.application.dto.result;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * 视频上传授权结果（EDD-OSS-DSN-CR-004 §8.1.1）。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VideoUploadResult {

    private String objectId;
    private String objectKey;
    private String uploadUrl;
    /**
     * 可选封面对象键；无封面时为 null
     */
    private String coverObjectKey;
    /**
     * 可选封面预签名地址；无封面时为 null
     */
    private String coverUploadUrl;
    private String uploadMode;
    private Instant expiresAt;
    private Long maxSizeBytes;

}
