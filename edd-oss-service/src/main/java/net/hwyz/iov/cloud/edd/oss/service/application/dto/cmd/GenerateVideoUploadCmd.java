package net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 申请视频上传命令（EDD-OSS-DSN-CR-004 §8.1.1）。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GenerateVideoUploadCmd {

    private String originalFilename;
    private String contentType;
    private Long size;
    /**
     * 可选封面原始文件名；为空表示无封面
     */
    private String coverOriginalFilename;
    /**
     * 可选封面声明 MIME
     */
    private String coverContentType;
    /**
     * 可选封面声明大小
     */
    private Long coverSize;

}
