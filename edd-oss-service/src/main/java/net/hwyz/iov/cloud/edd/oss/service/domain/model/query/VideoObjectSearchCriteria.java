package net.hwyz.iov.cloud.edd.oss.service.domain.model.query;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoStatus;

import java.time.Instant;

/**
 * 视频对象搜索条件（EDD-OSS-DSN-CR-004 §6.2、§8.2）。
 * <p>
 * 排序固定 {@code id DESC}，排序字段不得由客户端传入；{@code status} 为空时缺省
 * 返回 PENDING + UPLOADED 并排除 DELETED。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VideoObjectSearchCriteria {

    /**
     * 调用方归属（可选，MPT 场景）
     */
    private String serviceName;
    /**
     * 视频状态（可选）
     */
    private VideoStatus status;
    /**
     * 声明/实际视频 MIME（可选）
     */
    private String contentType;
    /**
     * 对象键（精确匹配）
     */
    private String objectKey;
    /**
     * 原始文件名（前缀匹配）
     */
    private String originalFilenamePrefix;
    /**
     * 上传完成时间下界（含）
     */
    private Instant uploadBeginTime;
    /**
     * 上传完成时间上界（含）
     */
    private Instant uploadEndTime;

}
