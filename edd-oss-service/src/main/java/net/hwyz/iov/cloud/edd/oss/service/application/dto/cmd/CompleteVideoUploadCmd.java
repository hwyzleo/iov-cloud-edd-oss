package net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 完成视频上传命令（EDD-OSS-DSN-CR-004 §8.1.2）。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompleteVideoUploadCmd {

    private String objectId;
    /**
     * 调用方服务名；Service API 来自 X-Caller-Service，MPT 固定 edd-oss
     */
    private String callerService;
    /**
     * 操作人；MPT 来自 SecurityUtils，Service API 为空
     */
    private String operator;

}
