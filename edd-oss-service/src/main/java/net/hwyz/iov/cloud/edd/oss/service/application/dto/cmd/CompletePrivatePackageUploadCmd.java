package net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 完成私有资源包上传核验命令（EDD-OSS-DSN-CR-005 §8.1.3）。
 * <p>
 * 服务端只使用数据库登记的 bucket/objectKey/声明值，不接受调用方覆盖。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompletePrivatePackageUploadCmd {

    private String objectId;
    private String callerService;

}
