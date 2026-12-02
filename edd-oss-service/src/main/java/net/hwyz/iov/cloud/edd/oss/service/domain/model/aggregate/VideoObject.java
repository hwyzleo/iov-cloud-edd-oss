package net.hwyz.iov.cloud.edd.oss.service.domain.model.aggregate;

import lombok.Getter;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.ImageMimeType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.ObjectAccessPermission;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.StorageProvider;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoMimeType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoStatus;

import java.time.Instant;

/**
 * 视频对象聚合根（EDD-OSS-DSN-CR-004 §4.1、§4.2）。
 * <p>
 * 状态只能经领域方法流转：{@code PENDING → UPLOADED → DELETED}；{@code UPLOADED} 只能由
 * complete HEAD 核验通过后产生，{@code DELETED} 为终态。封面为可选内嵌对象，随视频一同
 * 申请、直传与完成确认，不建立独立生命周期。
 * <p>
 * 封面声明 MIME 在 PENDING 阶段即写入 {@code coverContentType}（用于生成对象键与核验一致性），
 * 而 {@code coverSize}/{@code coverEtag} 等实际元数据仅在 UPLOADED 后写入。
 *
 * @author hwyz_leo
 */
@Getter
public class VideoObject {

    /**
     * 数据库内部主键
     */
    private Long id;
    /**
     * 外部对象标识（UUID）
     */
    private final String objectId;
    /**
     * 存储提供方
     */
    private final StorageProvider provider;
    /**
     * 签名时的 COS 地域快照
     */
    private final String region;
    /**
     * 签名时的公有读 Bucket 快照
     */
    private final String bucketName;
    /**
     * 服务端生成的视频对象键
     */
    private final String objectKey;
    /**
     * 调用方归属（X-Caller-Service；MPT 固定 edd-oss）
     */
    private final String serviceName;
    /**
     * 原始文件名，仅元数据，不进入对象键
     */
    private final String originalFilename;
    /**
     * 声明视频 MIME
     */
    private final VideoMimeType declaredContentType;
    /**
     * 声明大小
     */
    private final long declaredSize;
    /**
     * HEAD 观察到的实际视频 MIME
     */
    private VideoMimeType actualContentType;
    /**
     * HEAD 观察到的实际大小
     */
    private Long actualSize;
    /**
     * 视频 ETag
     */
    private String etag;
    /**
     * 访问权限，固定公有读私有写
     */
    private final ObjectAccessPermission permission;
    /**
     * 当前状态
     */
    private VideoStatus status;
    /**
     * 上传凭证过期时间
     */
    private final Instant expireTime;
    /**
     * 完成确认时间
     */
    private Instant uploadTime;
    /**
     * 删除时间
     */
    private Instant deleteTime;
    /**
     * 删除人
     */
    private String deleteBy;
    /**
     * 可选封面对象键，为空表示无封面
     */
    private final String coverObjectKey;
    /**
     * 封面声明 MIME（UPLOADED 后与 HEAD 实际值一致）
     */
    private final ImageMimeType coverContentType;
    /**
     * 封面实际大小
     */
    private Long coverSize;
    /**
     * 封面 ETag
     */
    private String coverEtag;
    /**
     * 乐观锁版本
     */
    private Integer rowVersion;
    /**
     * 创建方服务
     */
    private final String createBy;
    /**
     * 审计创建时间
     */
    private final Instant createTime;
    /**
     * 最后修改方
     */
    private String modifyBy;
    /**
     * 审计修改时间
     */
    private Instant modifyTime;

    private VideoObject(Long id, String objectId, StorageProvider provider, String region, String bucketName,
                        String objectKey, String serviceName, String originalFilename, VideoMimeType declaredContentType,
                        long declaredSize, VideoMimeType actualContentType, Long actualSize, String etag,
                        ObjectAccessPermission permission, VideoStatus status, Instant expireTime, Instant uploadTime,
                        Instant deleteTime, String deleteBy, String coverObjectKey, ImageMimeType coverContentType,
                        Long coverSize, String coverEtag, Integer rowVersion, String createBy, Instant createTime,
                        String modifyBy, Instant modifyTime) {
        this.id = id;
        this.objectId = objectId;
        this.provider = provider;
        this.region = region;
        this.bucketName = bucketName;
        this.objectKey = objectKey;
        this.serviceName = serviceName;
        this.originalFilename = originalFilename;
        this.declaredContentType = declaredContentType;
        this.declaredSize = declaredSize;
        this.actualContentType = actualContentType;
        this.actualSize = actualSize;
        this.etag = etag;
        this.permission = permission;
        this.status = status;
        this.expireTime = expireTime;
        this.uploadTime = uploadTime;
        this.deleteTime = deleteTime;
        this.deleteBy = deleteBy;
        this.coverObjectKey = coverObjectKey;
        this.coverContentType = coverContentType;
        this.coverSize = coverSize;
        this.coverEtag = coverEtag;
        this.rowVersion = rowVersion;
        this.createBy = createBy;
        this.createTime = createTime;
        this.modifyBy = modifyBy;
        this.modifyTime = modifyTime;
    }

    /**
     * 创建 PENDING 视频对象登记。
     *
     * @param objectId          对象标识
     * @param provider          存储提供方
     * @param region            COS 地域
     * @param bucketName        公有读 Bucket
     * @param objectKey         服务端生成的视频对象键
     * @param serviceName       调用方归属
     * @param originalFilename  原始文件名
     * @param declaredContentType 声明视频 MIME
     * @param declaredSize      声明大小
     * @param permission        访问权限
     * @param expireTime        上传凭证过期时间
     * @param coverObjectKey    可选封面对象键
     * @param coverContentType  可选封面声明 MIME
     * @param operator          创建方
     * @param now               申请时间
     * @return 新建视频对象
     */
    public static VideoObject pending(String objectId, StorageProvider provider, String region, String bucketName,
                                      String objectKey, String serviceName, String originalFilename,
                                      VideoMimeType declaredContentType, long declaredSize,
                                      ObjectAccessPermission permission, Instant expireTime, String coverObjectKey,
                                      ImageMimeType coverContentType, String operator, Instant now) {
        return new VideoObject(null, objectId, provider, region, bucketName, objectKey, serviceName, originalFilename,
                declaredContentType, declaredSize, null, null, null, permission, VideoStatus.PENDING, expireTime,
                null, null, null, coverObjectKey, coverContentType, null, null, 1, operator, now, operator, now);
    }

    /**
     * 从持久化状态还原聚合根（仅基础设施转换器使用）。
     *
     * @return 还原的视频对象
     */
    public static VideoObject restore(Long id, String objectId, StorageProvider provider, String region,
                                      String bucketName, String objectKey, String serviceName, String originalFilename,
                                      VideoMimeType declaredContentType, long declaredSize,
                                      VideoMimeType actualContentType, Long actualSize, String etag,
                                      ObjectAccessPermission permission, VideoStatus status, Instant expireTime,
                                      Instant uploadTime, Instant deleteTime, String deleteBy, String coverObjectKey,
                                      ImageMimeType coverContentType, Long coverSize, String coverEtag,
                                      Integer rowVersion, String createBy, Instant createTime, String modifyBy,
                                      Instant modifyTime) {
        return new VideoObject(id, objectId, provider, region, bucketName, objectKey, serviceName, originalFilename,
                declaredContentType, declaredSize, actualContentType, actualSize, etag, permission, status, expireTime,
                uploadTime, deleteTime, deleteBy, coverObjectKey, coverContentType, coverSize, coverEtag, rowVersion,
                createBy, createTime, modifyBy, modifyTime);
    }

    /**
     * HEAD 核验全部一致后的上传成功事实：PENDING → UPLOADED。
     *
     * @param actualContentType      实际视频 MIME
     * @param actualSize             实际视频大小
     * @param etag                   视频 ETag
     * @param actualCoverContentType 实际封面 MIME，无封面时传 null
     * @param actualCoverSize        实际封面大小，无封面时传 null
     * @param actualCoverEtag        封面 ETag，无封面时传 null
     * @param operator               修改方
     * @param now                    确认时间
     */
    public void markUploaded(VideoMimeType actualContentType, long actualSize, String etag,
                             ImageMimeType actualCoverContentType, Long actualCoverSize, String actualCoverEtag,
                             String operator, Instant now) {
        if (status != VideoStatus.PENDING) {
            throw new IllegalStateException("video object " + objectId + " is not PENDING");
        }
        if (isExpired(now)) {
            throw new IllegalStateException("video object " + objectId + " upload task has expired");
        }
        if (actualContentType == null || actualSize <= 0 || etag == null || etag.isBlank()) {
            throw new IllegalArgumentException("actual video metadata is required to mark uploaded");
        }
        if (hasCover()) {
            if (actualCoverContentType == null || actualCoverSize == null || actualCoverSize <= 0
                    || actualCoverEtag == null || actualCoverEtag.isBlank()) {
                throw new IllegalArgumentException("actual cover metadata is required when cover is declared");
            }
            if (actualCoverContentType != coverContentType) {
                throw new IllegalArgumentException("actual cover content type does not match declared cover");
            }
        }
        this.actualContentType = actualContentType;
        this.actualSize = actualSize;
        this.etag = etag;
        this.coverSize = hasCover() ? actualCoverSize : null;
        this.coverEtag = hasCover() ? actualCoverEtag : null;
        this.status = VideoStatus.UPLOADED;
        this.uploadTime = now;
        this.modifyBy = operator;
        this.modifyTime = now;
    }

    /**
     * 删除事实：PENDING/UPLOADED → DELETED，保留元数据与审计信息。
     *
     * @param operator 操作人
     * @param now      删除时间
     */
    public void markDeleted(String operator, Instant now) {
        if (status == VideoStatus.DELETED) {
            throw new IllegalStateException("video object " + objectId + " is already DELETED");
        }
        this.status = VideoStatus.DELETED;
        this.deleteTime = now;
        this.deleteBy = operator;
        this.modifyBy = operator;
        this.modifyTime = now;
    }

    /**
     * 是否属于指定调用方。
     *
     * @param callerServiceName 调用方服务名
     * @return 是否归属
     */
    public boolean belongsTo(String callerServiceName) {
        return serviceName != null && serviceName.equals(callerServiceName);
    }

    /**
     * PENDING 上传任务是否已过期。
     *
     * @param now 当前时间
     * @return 是否过期
     */
    public boolean isExpired(Instant now) {
        return status == VideoStatus.PENDING && !now.isBefore(expireTime);
    }

    /**
     * 是否已核验上传。
     *
     * @return 是否 UPLOADED
     */
    public boolean isUploaded() {
        return status == VideoStatus.UPLOADED;
    }

    /**
     * 是否待上传。
     *
     * @return 是否 PENDING
     */
    public boolean isPending() {
        return status == VideoStatus.PENDING;
    }

    /**
     * 是否已删除。
     *
     * @return 是否 DELETED
     */
    public boolean isDeleted() {
        return status == VideoStatus.DELETED;
    }

    /**
     * 是否声明了封面。
     *
     * @return 是否存在封面对象键
     */
    public boolean hasCover() {
        return coverObjectKey != null && !coverObjectKey.isBlank();
    }

    /**
     * 条件更新成功后递增乐观锁版本。
     *
     * @param modifier 修改方
     * @param now      修改时间
     */
    public void increaseRowVersion(String modifier, Instant now) {
        this.rowVersion = (rowVersion == null ? 1 : rowVersion) + 1;
        this.modifyBy = modifier;
        this.modifyTime = now;
    }

    /**
     * 记录数据库主键（插入成功后回填）。
     *
     * @param id 主键
     */
    public void assignId(Long id) {
        this.id = id;
    }

}
