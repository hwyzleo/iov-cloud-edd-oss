package net.hwyz.iov.cloud.edd.oss.service.domain.repository;

import net.hwyz.iov.cloud.edd.oss.service.domain.model.aggregate.PrivatePackageObject;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageBusinessType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.query.PrivatePackageSearchCriteria;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * 私有资源包仓储（EDD-OSS-DSN-CR-005 §6.2）。
 * <p>
 * 不得返回 PO、Page 或任何 MyBatis 类型；不使用物理删除；状态更新必须带当前状态与
 * {@code row_version} 条件。
 *
 * @author hwyz_leo
 */
public interface PrivatePackageRepository {

    /**
     * 按 objectId 查询。
     *
     * @param objectId 对象标识
     * @return 私有资源包
     */
    Optional<PrivatePackageObject> findByObjectId(String objectId);

    /**
     * 按调用方幂等键查询。
     *
     * @param callerService 调用方服务名
     * @param businessType  业务类型
     * @param requestId     幂等键
     * @return 私有资源包
     */
    Optional<PrivatePackageObject> findByRequest(String callerService, PrivatePackageBusinessType businessType,
                                                 String requestId);

    /**
     * 插入 AUTHORIZED 登记。
     *
     * @param privatePackage 私有资源包
     * @return 已回填主键的私有资源包
     */
    PrivatePackageObject insert(PrivatePackageObject privatePackage);

    /**
     * 记录首次 complete 受理时间：仅当 received_at 为空且状态 AUTHORIZED。
     *
     * @param privatePackage 私有资源包
     * @return 是否写入
     */
    boolean recordCompleteReceived(PrivatePackageObject privatePackage);

    /**
     * 条件更新 AUTHORIZED → UPLOADED（object_id + status + row_version）。
     *
     * @param privatePackage 私有资源包
     * @return 是否更新成功
     */
    boolean updateAuthorizedToUploaded(PrivatePackageObject privatePackage);

    /**
     * 条件更新 AUTHORIZED → FAILED（object_id + status + row_version）。
     *
     * @param privatePackage 私有资源包
     * @return 是否更新成功
     */
    boolean updateAuthorizedToFailed(PrivatePackageObject privatePackage);

    /**
     * 条件更新 AUTHORIZED → EXPIRED（object_id + status + row_version）。
     *
     * @param privatePackage 私有资源包
     * @return 是否更新成功
     */
    boolean updateAuthorizedToExpired(PrivatePackageObject privatePackage);

    /**
     * 条件更新 AUTHORIZED → DELETED（object_id + status + row_version，仅管理端）。
     *
     * @param privatePackage 私有资源包
     * @return 是否更新成功
     */
    boolean updateAuthorizedToDeleted(PrivatePackageObject privatePackage);

    /**
     * 条件更新 UPLOADED → DELETED（object_id + status + row_version，仅管理端）。
     *
     * @param privatePackage 私有资源包
     * @return 是否更新成功
     */
    boolean updateUploadedToDeleted(PrivatePackageObject privatePackage);

    /**
     * 小批量将已到期的 AUTHORIZED 记录条件更新为 EXPIRED。
     *
     * @param now       当前时间
     * @param batchSize 单批上限
     * @return 更新行数
     */
    int expireAuthorizedBatch(Instant now, int batchSize);

    /**
     * 条件搜索（数据库物理分页由调用侧分页插件驱动），排序固定 id DESC。
     *
     * @param criteria 搜索条件
     * @return 私有资源包列表
     */
    List<PrivatePackageObject> search(PrivatePackageSearchCriteria criteria);

}
