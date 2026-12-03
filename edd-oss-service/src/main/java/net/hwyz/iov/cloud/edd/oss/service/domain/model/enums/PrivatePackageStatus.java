package net.hwyz.iov.cloud.edd.oss.service.domain.model.enums;

/**
 * 私有资源包对象状态（EDD-OSS-DSN-CR-005 §4.2）。
 * <p>
 * {@code UPLOADED} 只能由 complete HEAD 核验通过后产生；{@code FAILED}/{@code EXPIRED}/{@code DELETED}
 * 为终态，重新上传必须使用新的 requestId。
 *
 * @author hwyz_leo
 */
public enum PrivatePackageStatus {

    /**
     * 已授权，等待真实 PUT 与 complete 核验
     */
    AUTHORIZED,
    /**
     * 已通过 HEAD 核验并完成条件更新
     */
    UPLOADED,
    /**
     * 确定性核验失败，终态
     */
    FAILED,
    /**
     * 上传授权已过期，终态
     */
    EXPIRED,
    /**
     * 管理端删除，终态；仅 MPT 通道产生
     */
    DELETED

}
