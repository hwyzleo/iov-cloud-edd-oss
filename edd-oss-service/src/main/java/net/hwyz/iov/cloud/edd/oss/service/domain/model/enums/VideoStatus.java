package net.hwyz.iov.cloud.edd.oss.service.domain.model.enums;

/**
 * 视频对象状态（EDD-OSS-DSN-CR-004 §4.2）。
 * <p>
 * 主状态仅允许 {@code PENDING → UPLOADED → DELETED}；{@code DELETED} 为终态。
 * 过期是时间属性，不引入 EXPIRED 状态；本期不启用 UPLOADING。
 *
 * @author hwyz_leo
 */
public enum VideoStatus {

    /**
     * 已签发上传凭证并登记，等待真实 PUT 与 complete 核验
     */
    PENDING,
    /**
     * 已通过 HEAD 核验并完成条件更新
     */
    UPLOADED,
    /**
     * 已删除（保留数据库记录），终态
     */
    DELETED

}
