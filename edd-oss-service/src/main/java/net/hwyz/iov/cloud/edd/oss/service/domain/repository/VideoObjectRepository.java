package net.hwyz.iov.cloud.edd.oss.service.domain.repository;

import net.hwyz.iov.cloud.edd.oss.service.domain.model.aggregate.VideoObject;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.query.VideoObjectSearchCriteria;

import java.util.List;
import java.util.Optional;

/**
 * 视频对象仓储（EDD-OSS-DSN-CR-004 §6.2）。
 * <p>
 * 不得返回 PO、Page 或任何 MyBatis 类型；不使用物理删除；状态更新必须带当前状态与
 * {@code row_version} 条件。
 *
 * @author hwyz_leo
 */
public interface VideoObjectRepository {

    /**
     * 按 objectId 查询。
     *
     * @param objectId 对象标识
     * @return 视频对象
     */
    Optional<VideoObject> findByObjectId(String objectId);

    /**
     * 插入 PENDING 登记。
     *
     * @param videoObject 视频对象
     * @return 已回填主键的视频对象
     */
    VideoObject insert(VideoObject videoObject);

    /**
     * 条件更新 PENDING → UPLOADED（object_id + status + row_version）。
     *
     * @param videoObject 视频对象
     * @return 是否更新成功
     */
    boolean updatePendingToUploaded(VideoObject videoObject);

    /**
     * 条件更新 PENDING → DELETED（object_id + status + row_version）。
     *
     * @param videoObject 视频对象
     * @return 是否更新成功
     */
    boolean updatePendingToDeleted(VideoObject videoObject);

    /**
     * 条件更新 UPLOADED → DELETED（object_id + status + row_version）。
     *
     * @param videoObject 视频对象
     * @return 是否更新成功
     */
    boolean updateUploadedToDeleted(VideoObject videoObject);

    /**
     * 条件搜索（数据库物理分页由调用侧分页插件驱动），排序固定 id DESC。
     *
     * @param criteria 搜索条件
     * @return 视频对象列表
     */
    List<VideoObject> search(VideoObjectSearchCriteria criteria);

}
