package net.hwyz.iov.cloud.edd.oss.service.infrastructure.persistence.converter;

import com.github.pagehelper.Page;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.aggregate.VideoObject;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.ImageMimeType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.ObjectAccessPermission;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.StorageProvider;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoMimeType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoStatus;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.persistence.po.VideoObjectPo;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 视频对象 PO ↔ Domain 转换器（EDD-OSS-DSN-CR-004 §5）。
 * <p>
 * 时间契约：Domain 使用 {@link Instant}，PO 使用 {@link Date}。
 *
 * @author hwyz_leo
 */
public final class VideoObjectPoConverter {

    private VideoObjectPoConverter() {
    }

    /**
     * PO 转领域对象。
     *
     * @param po 持久化对象
     * @return 领域对象；入参为 null 时返回 null
     */
    public static VideoObject toDomain(VideoObjectPo po) {
        if (po == null) {
            return null;
        }
        return VideoObject.restore(po.getId(), po.getObjectId(), toProvider(po.getProvider()), po.getRegion(),
                po.getBucketName(), po.getObjectKey(), po.getServiceName(), po.getOriginalFilename(),
                toVideoMimeType(po.getDeclaredContentType()), po.getDeclaredSize() == null ? 0L : po.getDeclaredSize(),
                toVideoMimeType(po.getActualContentType()), po.getActualSize(), po.getEtag(),
                toPermission(po.getPermission()), VideoStatus.valueOf(po.getStatus()), toInstant(po.getExpireTime()),
                toInstant(po.getUploadTime()), toInstant(po.getDeleteTime()), po.getDeleteBy(),
                po.getCoverObjectKey(), toImageMimeType(po.getCoverContentType()), po.getCoverSize(), po.getCoverEtag(),
                po.getRowVersion(), po.getCreateBy(), toInstant(po.getCreateTime()), po.getModifyBy(),
                toInstant(po.getModifyTime()));
    }

    /**
     * PO 列表转领域对象列表，并保留平台分页元数据。
     *
     * @param poList 持久化对象列表
     * @return 领域对象列表
     */
    public static List<VideoObject> toDomainList(List<VideoObjectPo> poList) {
        List<VideoObject> domainList = new ArrayList<>(poList.size());
        for (VideoObjectPo po : poList) {
            domainList.add(toDomain(po));
        }
        if (poList instanceof Page<?> sourcePage) {
            Page<VideoObject> targetPage = new Page<>(sourcePage.getPageNum(), sourcePage.getPageSize(),
                    sourcePage.isCount());
            targetPage.setTotal(sourcePage.getTotal());
            targetPage.addAll(domainList);
            return targetPage;
        }
        return domainList;
    }

    /**
     * 领域对象转 PO。
     *
     * @param videoObject 领域对象
     * @return 持久化对象
     */
    public static VideoObjectPo fromDomain(VideoObject videoObject) {
        VideoObjectPo po = VideoObjectPo.builder()
                .id(videoObject.getId())
                .objectId(videoObject.getObjectId())
                .provider(videoObject.getProvider().name())
                .region(videoObject.getRegion())
                .bucketName(videoObject.getBucketName())
                .objectKey(videoObject.getObjectKey())
                .serviceName(videoObject.getServiceName())
                .originalFilename(videoObject.getOriginalFilename())
                .declaredContentType(videoObject.getDeclaredContentType().getValue())
                .declaredSize(videoObject.getDeclaredSize())
                .actualContentType(videoObject.getActualContentType() == null ? null
                        : videoObject.getActualContentType().getValue())
                .actualSize(videoObject.getActualSize())
                .etag(videoObject.getEtag())
                .permission(videoObject.getPermission().name())
                .status(videoObject.getStatus().name())
                .expireTime(toDate(videoObject.getExpireTime()))
                .uploadTime(toDate(videoObject.getUploadTime()))
                .deleteTime(toDate(videoObject.getDeleteTime()))
                .deleteBy(videoObject.getDeleteBy())
                .coverObjectKey(videoObject.getCoverObjectKey())
                .coverContentType(videoObject.getCoverContentType() == null ? null
                        : videoObject.getCoverContentType().getValue())
                .coverSize(videoObject.getCoverSize())
                .coverEtag(videoObject.getCoverEtag())
                .build();
        po.setCreateBy(videoObject.getCreateBy());
        po.setCreateTime(toDate(videoObject.getCreateTime()));
        po.setModifyBy(videoObject.getModifyBy());
        po.setModifyTime(toDate(videoObject.getModifyTime()));
        po.setRowVersion(videoObject.getRowVersion());
        po.setRowValid(Boolean.TRUE);
        return po;
    }

    private static StorageProvider toProvider(String provider) {
        return provider == null ? null : StorageProvider.valueOf(provider);
    }

    private static ObjectAccessPermission toPermission(String permission) {
        return permission == null ? null : ObjectAccessPermission.valueOf(permission);
    }

    private static VideoMimeType toVideoMimeType(String value) {
        return value == null ? null : VideoMimeType.fromDeclared(value).orElse(null);
    }

    private static ImageMimeType toImageMimeType(String value) {
        return value == null ? null : ImageMimeType.fromDeclared(value).orElse(null);
    }

    private static Instant toInstant(Date date) {
        return date == null ? null : date.toInstant();
    }

    private static Date toDate(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

}
