package net.hwyz.iov.cloud.edd.oss.service.domain.model.query;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageBusinessType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageStatus;

import java.time.Instant;

/**
 * 私有资源包搜索条件（EDD-OSS-DSN-CR-005 §6.2、§8.1.5、§8.2）。
 * <p>
 * Service 通道的 {@code callerService} 必填且由服务端注入；MPT 通道可为空。排序固定 id DESC。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PrivatePackageSearchCriteria {

    /**
     * 调用方归属；Service 通道必填，MPT 通道可空
     */
    private String callerService;
    /**
     * 业务类型（可选）
     */
    private PrivatePackageBusinessType businessType;
    /**
     * 状态（可选）
     */
    private PrivatePackageStatus status;
    /**
     * 对象键（可选，精确匹配）
     */
    private String objectKey;
    /**
     * 调用方幂等键（可选，精确匹配）
     */
    private String requestId;
    /**
     * 授权时间下界（含）
     */
    private Instant beginTime;
    /**
     * 授权时间上界（不含）
     */
    private Instant endTime;
    /**
     * 是否排除 DELETED；MPT 列表缺省排除
     */
    private boolean excludeDeleted;

}
