package net.hwyz.iov.cloud.edd.oss.service.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.aggregate.VideoObject;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoStatus;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.query.VideoObjectSearchCriteria;
import net.hwyz.iov.cloud.edd.oss.service.domain.repository.VideoObjectRepository;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.persistence.converter.VideoObjectPoConverter;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.persistence.mapper.VideoObjectMapper;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.persistence.po.VideoObjectPo;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 视频对象仓储实现（EDD-OSS-DSN-CR-004 §6.2）。
 * <p>
 * 条件更新同时校验当前状态与 {@code row_version}；不使用物理删除；排序固定 id DESC；
 * 列表缺省返回 PENDING + UPLOADED 并排除 DELETED。
 *
 * @author hwyz_leo
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class VideoObjectRepositoryImpl implements VideoObjectRepository {

    private static final String LIKE_ESCAPE = "\\";

    private final VideoObjectMapper videoObjectMapper;

    @Override
    public Optional<VideoObject> findByObjectId(String objectId) {
        VideoObjectPo po = videoObjectMapper.selectOne(new LambdaQueryWrapper<VideoObjectPo>()
                .eq(VideoObjectPo::getObjectId, objectId)
                .last("LIMIT 1"));
        return Optional.ofNullable(VideoObjectPoConverter.toDomain(po));
    }

    @Override
    public VideoObject insert(VideoObject videoObject) {
        VideoObjectPo po = VideoObjectPoConverter.fromDomain(videoObject);
        if (po.getCreateTime() == null) {
            po.setCreateTime(new Timestamp(System.currentTimeMillis()));
        }
        if (po.getModifyTime() == null) {
            po.setModifyTime(new Timestamp(System.currentTimeMillis()));
        }
        if (po.getRowVersion() == null) {
            po.setRowVersion(1);
        }
        if (po.getRowValid() == null) {
            po.setRowValid(Boolean.TRUE);
        }
        videoObjectMapper.insert(po);
        videoObject.assignId(po.getId());
        return videoObject;
    }

    @Override
    public boolean updatePendingToUploaded(VideoObject videoObject) {
        Timestamp now = nowOf(videoObject);
        String modifier = modifierOf(videoObject);
        LambdaUpdateWrapper<VideoObjectPo> wrapper = new LambdaUpdateWrapper<VideoObjectPo>()
                .set(VideoObjectPo::getStatus, VideoStatus.UPLOADED.name())
                .set(VideoObjectPo::getActualContentType, videoObject.getActualContentType() == null ? null
                        : videoObject.getActualContentType().getValue())
                .set(VideoObjectPo::getActualSize, videoObject.getActualSize())
                .set(VideoObjectPo::getEtag, videoObject.getEtag())
                .set(VideoObjectPo::getCoverSize, videoObject.getCoverSize())
                .set(VideoObjectPo::getCoverEtag, videoObject.getCoverEtag())
                .set(VideoObjectPo::getUploadTime, now)
                .set(VideoObjectPo::getModifyBy, modifier)
                .set(VideoObjectPo::getModifyTime, now)
                .setSql("row_version = row_version + 1")
                .eq(VideoObjectPo::getObjectId, videoObject.getObjectId())
                .eq(VideoObjectPo::getStatus, VideoStatus.PENDING.name())
                .eq(VideoObjectPo::getRowVersion, videoObject.getRowVersion());
        int rows = videoObjectMapper.update(null, wrapper);
        if (rows > 0) {
            videoObject.increaseRowVersion(modifier, now.toInstant());
        }
        return rows > 0;
    }

    @Override
    public boolean updatePendingToDeleted(VideoObject videoObject) {
        return updateToDeleted(videoObject, VideoStatus.PENDING);
    }

    @Override
    public boolean updateUploadedToDeleted(VideoObject videoObject) {
        return updateToDeleted(videoObject, VideoStatus.UPLOADED);
    }

    @Override
    public List<VideoObject> search(VideoObjectSearchCriteria criteria) {
        LambdaQueryWrapper<VideoObjectPo> wrapper = new LambdaQueryWrapper<>();
        if (criteria.getServiceName() != null && !criteria.getServiceName().isBlank()) {
            wrapper.eq(VideoObjectPo::getServiceName, criteria.getServiceName());
        }
        if (criteria.getStatus() != null) {
            wrapper.eq(VideoObjectPo::getStatus, criteria.getStatus().name());
        } else {
            wrapper.in(VideoObjectPo::getStatus, VideoStatus.PENDING.name(), VideoStatus.UPLOADED.name());
        }
        String contentType = criteria.getContentType();
        if (contentType != null && !contentType.isBlank()) {
            String normalizedContentType = contentType.trim().toLowerCase(Locale.ROOT);
            wrapper.and(condition -> condition.eq(VideoObjectPo::getActualContentType, normalizedContentType)
                    .or(nested -> nested.isNull(VideoObjectPo::getActualContentType)
                            .eq(VideoObjectPo::getDeclaredContentType, normalizedContentType)));
        }
        if (criteria.getObjectKey() != null && !criteria.getObjectKey().isBlank()) {
            wrapper.eq(VideoObjectPo::getObjectKey, criteria.getObjectKey());
        }
        if (criteria.getOriginalFilenamePrefix() != null && !criteria.getOriginalFilenamePrefix().isBlank()) {
            wrapper.likeRight(VideoObjectPo::getOriginalFilename,
                    escapeLike(criteria.getOriginalFilenamePrefix()));
        }
        if (criteria.getUploadBeginTime() != null) {
            wrapper.ge(VideoObjectPo::getUploadTime, Timestamp.from(criteria.getUploadBeginTime()));
        }
        if (criteria.getUploadEndTime() != null) {
            wrapper.le(VideoObjectPo::getUploadTime, Timestamp.from(criteria.getUploadEndTime()));
        }
        wrapper.orderByDesc(VideoObjectPo::getId);
        return VideoObjectPoConverter.toDomainList(videoObjectMapper.selectList(wrapper));
    }

    private boolean updateToDeleted(VideoObject videoObject, VideoStatus expectedStatus) {
        Timestamp now = nowOf(videoObject);
        String modifier = modifierOf(videoObject);
        LambdaUpdateWrapper<VideoObjectPo> wrapper = new LambdaUpdateWrapper<VideoObjectPo>()
                .set(VideoObjectPo::getStatus, VideoStatus.DELETED.name())
                .set(VideoObjectPo::getDeleteTime, now)
                .set(VideoObjectPo::getDeleteBy, videoObject.getDeleteBy())
                .set(VideoObjectPo::getModifyBy, modifier)
                .set(VideoObjectPo::getModifyTime, now)
                .setSql("row_version = row_version + 1")
                .eq(VideoObjectPo::getObjectId, videoObject.getObjectId())
                .eq(VideoObjectPo::getStatus, expectedStatus.name())
                .eq(VideoObjectPo::getRowVersion, videoObject.getRowVersion());
        int rows = videoObjectMapper.update(null, wrapper);
        if (rows > 0) {
            videoObject.increaseRowVersion(modifier, now.toInstant());
        }
        return rows > 0;
    }

    private static String modifierOf(VideoObject videoObject) {
        String modifyBy = videoObject.getModifyBy();
        return modifyBy == null || modifyBy.isBlank() ? videoObject.getServiceName() : modifyBy;
    }

    private static Timestamp nowOf(VideoObject videoObject) {
        return videoObject.getModifyTime() == null ? new Timestamp(System.currentTimeMillis())
                : Timestamp.from(videoObject.getModifyTime());
    }

    static String escapeLike(String value) {
        return value.replace(LIKE_ESCAPE, LIKE_ESCAPE + LIKE_ESCAPE)
                .replace("%", LIKE_ESCAPE + "%")
                .replace("_", LIKE_ESCAPE + "_");
    }

}
