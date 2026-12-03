package net.hwyz.iov.cloud.edd.oss.service.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.aggregate.PrivatePackageObject;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageBusinessType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageStatus;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.query.PrivatePackageSearchCriteria;
import net.hwyz.iov.cloud.edd.oss.service.domain.repository.PrivatePackageRepository;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.persistence.converter.PrivatePackagePoConverter;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.persistence.mapper.PrivatePackageMapper;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.persistence.po.PrivatePackagePo;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * 私有资源包仓储实现（EDD-OSS-DSN-CR-005 §6.2）。
 * <p>
 * 条件更新同时校验状态与 {@code row_version}；不使用物理删除；排序固定 id DESC；
 * Service 通道通过必填 {@code callerService} 强制隔离。
 *
 * @author hwyz_leo
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class PrivatePackageRepositoryImpl implements PrivatePackageRepository {

    private static final String SYSTEM_MODIFIER = "system";

    private final PrivatePackageMapper privatePackageMapper;

    @Override
    public Optional<PrivatePackageObject> findByObjectId(String objectId) {
        PrivatePackagePo po = privatePackageMapper.selectOne(new LambdaQueryWrapper<PrivatePackagePo>()
                .eq(PrivatePackagePo::getObjectId, objectId)
                .last("LIMIT 1"));
        return Optional.ofNullable(PrivatePackagePoConverter.toDomain(po));
    }

    @Override
    public Optional<PrivatePackageObject> findByRequest(String callerService,
                                                        PrivatePackageBusinessType businessType, String requestId) {
        PrivatePackagePo po = privatePackageMapper.selectOne(new LambdaQueryWrapper<PrivatePackagePo>()
                .eq(PrivatePackagePo::getCallerService, callerService)
                .eq(PrivatePackagePo::getBusinessType, businessType.name())
                .eq(PrivatePackagePo::getRequestId, requestId)
                .last("LIMIT 1"));
        return Optional.ofNullable(PrivatePackagePoConverter.toDomain(po));
    }

    @Override
    public PrivatePackageObject insert(PrivatePackageObject privatePackage) {
        PrivatePackagePo po = PrivatePackagePoConverter.fromDomain(privatePackage);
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
        privatePackageMapper.insert(po);
        privatePackage.assignId(po.getId());
        return privatePackage;
    }

    @Override
    public boolean recordCompleteReceived(PrivatePackageObject privatePackage) {
        Timestamp receivedAt = privatePackage.getReceivedAt() == null
                ? new Timestamp(System.currentTimeMillis())
                : Timestamp.from(privatePackage.getReceivedAt());
        String modifier = modifierOf(privatePackage);
        LambdaUpdateWrapper<PrivatePackagePo> wrapper = new LambdaUpdateWrapper<PrivatePackagePo>()
                .set(PrivatePackagePo::getReceivedAt, receivedAt)
                .set(PrivatePackagePo::getModifyBy, modifier)
                .set(PrivatePackagePo::getModifyTime, receivedAt)
                .setSql("row_version = row_version + 1")
                .eq(PrivatePackagePo::getObjectId, privatePackage.getObjectId())
                .eq(PrivatePackagePo::getStatus, PrivatePackageStatus.AUTHORIZED.name())
                .isNull(PrivatePackagePo::getReceivedAt);
        int rows = privatePackageMapper.update(null, wrapper);
        if (rows > 0) {
            privatePackage.increaseRowVersion(modifier, receivedAt.toInstant());
        }
        return rows > 0;
    }

    @Override
    public boolean updateAuthorizedToUploaded(PrivatePackageObject privatePackage) {
        Timestamp now = nowOf(privatePackage);
        String modifier = modifierOf(privatePackage);
        LambdaUpdateWrapper<PrivatePackagePo> wrapper = new LambdaUpdateWrapper<PrivatePackagePo>()
                .set(PrivatePackagePo::getStatus, PrivatePackageStatus.UPLOADED.name())
                .set(PrivatePackagePo::getActualSize, privatePackage.getActualSize())
                .set(PrivatePackagePo::getActualSha256, privatePackage.getActualSha256())
                .set(PrivatePackagePo::getEtag, privatePackage.getEtag())
                .set(PrivatePackagePo::getUploadedAt, now)
                .set(PrivatePackagePo::getReceivedAt, privatePackage.getReceivedAt() == null ? now
                        : Timestamp.from(privatePackage.getReceivedAt()))
                .set(PrivatePackagePo::getFailureReason, null)
                .set(PrivatePackagePo::getModifyBy, modifier)
                .set(PrivatePackagePo::getModifyTime, now)
                .setSql("row_version = row_version + 1")
                .eq(PrivatePackagePo::getObjectId, privatePackage.getObjectId())
                .eq(PrivatePackagePo::getStatus, PrivatePackageStatus.AUTHORIZED.name())
                .eq(PrivatePackagePo::getRowVersion, privatePackage.getRowVersion());
        int rows = privatePackageMapper.update(null, wrapper);
        if (rows > 0) {
            privatePackage.increaseRowVersion(modifier, now.toInstant());
        }
        return rows > 0;
    }

    @Override
    public boolean updateAuthorizedToFailed(PrivatePackageObject privatePackage) {
        Timestamp now = nowOf(privatePackage);
        String modifier = modifierOf(privatePackage);
        LambdaUpdateWrapper<PrivatePackagePo> wrapper = new LambdaUpdateWrapper<PrivatePackagePo>()
                .set(PrivatePackagePo::getStatus, PrivatePackageStatus.FAILED.name())
                .set(PrivatePackagePo::getFailureReason,
                        privatePackage.getFailureReason() == null ? null : privatePackage.getFailureReason().name())
                .set(PrivatePackagePo::getActualSize, privatePackage.getActualSize())
                .set(PrivatePackagePo::getActualSha256, privatePackage.getActualSha256())
                .set(PrivatePackagePo::getEtag, privatePackage.getEtag())
                .set(PrivatePackagePo::getModifyBy, modifier)
                .set(PrivatePackagePo::getModifyTime, now)
                .setSql("row_version = row_version + 1")
                .eq(PrivatePackagePo::getObjectId, privatePackage.getObjectId())
                .eq(PrivatePackagePo::getStatus, PrivatePackageStatus.AUTHORIZED.name())
                .eq(PrivatePackagePo::getRowVersion, privatePackage.getRowVersion());
        int rows = privatePackageMapper.update(null, wrapper);
        if (rows > 0) {
            privatePackage.increaseRowVersion(modifier, now.toInstant());
        }
        return rows > 0;
    }

    @Override
    public boolean updateAuthorizedToExpired(PrivatePackageObject privatePackage) {
        Timestamp now = nowOf(privatePackage);
        String modifier = modifierOf(privatePackage);
        LambdaUpdateWrapper<PrivatePackagePo> wrapper = new LambdaUpdateWrapper<PrivatePackagePo>()
                .set(PrivatePackagePo::getStatus, PrivatePackageStatus.EXPIRED.name())
                .set(PrivatePackagePo::getModifyBy, modifier)
                .set(PrivatePackagePo::getModifyTime, now)
                .setSql("row_version = row_version + 1")
                .eq(PrivatePackagePo::getObjectId, privatePackage.getObjectId())
                .eq(PrivatePackagePo::getStatus, PrivatePackageStatus.AUTHORIZED.name())
                .eq(PrivatePackagePo::getRowVersion, privatePackage.getRowVersion());
        int rows = privatePackageMapper.update(null, wrapper);
        if (rows > 0) {
            privatePackage.increaseRowVersion(modifier, now.toInstant());
        }
        return rows > 0;
    }

    @Override
    public boolean updateAuthorizedToDeleted(PrivatePackageObject privatePackage) {
        return updateToDeleted(privatePackage, PrivatePackageStatus.AUTHORIZED);
    }

    @Override
    public boolean updateUploadedToDeleted(PrivatePackageObject privatePackage) {
        return updateToDeleted(privatePackage, PrivatePackageStatus.UPLOADED);
    }

    @Override
    public int expireAuthorizedBatch(Instant now, int batchSize) {
        if (batchSize <= 0) {
            throw new IllegalArgumentException("batchSize must be greater than 0");
        }
        Timestamp expireTime = Timestamp.from(now);
        LambdaUpdateWrapper<PrivatePackagePo> wrapper = new LambdaUpdateWrapper<PrivatePackagePo>()
                .set(PrivatePackagePo::getStatus, PrivatePackageStatus.EXPIRED.name())
                .set(PrivatePackagePo::getModifyBy, SYSTEM_MODIFIER)
                .set(PrivatePackagePo::getModifyTime, expireTime)
                .setSql("row_version = row_version + 1")
                .eq(PrivatePackagePo::getStatus, PrivatePackageStatus.AUTHORIZED.name())
                .le(PrivatePackagePo::getExpiresAt, expireTime)
                .last("LIMIT " + batchSize);
        return privatePackageMapper.update(null, wrapper);
    }

    @Override
    public List<PrivatePackageObject> search(PrivatePackageSearchCriteria criteria) {
        LambdaQueryWrapper<PrivatePackagePo> wrapper = new LambdaQueryWrapper<>();
        if (criteria.getCallerService() != null && !criteria.getCallerService().isBlank()) {
            wrapper.eq(PrivatePackagePo::getCallerService, criteria.getCallerService());
        }
        if (criteria.getBusinessType() != null) {
            wrapper.eq(PrivatePackagePo::getBusinessType, criteria.getBusinessType().name());
        }
        if (criteria.getStatus() != null) {
            wrapper.eq(PrivatePackagePo::getStatus, criteria.getStatus().name());
        }
        if (criteria.getObjectKey() != null && !criteria.getObjectKey().isBlank()) {
            wrapper.eq(PrivatePackagePo::getObjectKey, criteria.getObjectKey());
        }
        if (criteria.getRequestId() != null && !criteria.getRequestId().isBlank()) {
            wrapper.eq(PrivatePackagePo::getRequestId, criteria.getRequestId());
        }
        if (criteria.getBeginTime() != null) {
            wrapper.ge(PrivatePackagePo::getAuthorizedAt, Timestamp.from(criteria.getBeginTime()));
        }
        if (criteria.getEndTime() != null) {
            wrapper.lt(PrivatePackagePo::getAuthorizedAt, Timestamp.from(criteria.getEndTime()));
        }
        if (criteria.isExcludeDeleted()) {
            wrapper.ne(PrivatePackagePo::getStatus, PrivatePackageStatus.DELETED.name());
        }
        wrapper.orderByDesc(PrivatePackagePo::getId);
        return PrivatePackagePoConverter.toDomainList(privatePackageMapper.selectList(wrapper));
    }

    private boolean updateToDeleted(PrivatePackageObject privatePackage, PrivatePackageStatus expectedStatus) {
        Timestamp now = nowOf(privatePackage);
        String operator = privatePackage.getDeleteBy() == null || privatePackage.getDeleteBy().isBlank()
                ? privatePackage.getCallerService() : privatePackage.getDeleteBy();
        LambdaUpdateWrapper<PrivatePackagePo> wrapper = new LambdaUpdateWrapper<PrivatePackagePo>()
                .set(PrivatePackagePo::getStatus, PrivatePackageStatus.DELETED.name())
                .set(PrivatePackagePo::getDeleteTime, privatePackage.getDeleteTime() == null ? now
                        : Timestamp.from(privatePackage.getDeleteTime()))
                .set(PrivatePackagePo::getDeleteBy, operator)
                .set(PrivatePackagePo::getModifyBy, operator)
                .set(PrivatePackagePo::getModifyTime, now)
                .setSql("row_version = row_version + 1")
                .eq(PrivatePackagePo::getObjectId, privatePackage.getObjectId())
                .eq(PrivatePackagePo::getStatus, expectedStatus.name())
                .eq(PrivatePackagePo::getRowVersion, privatePackage.getRowVersion());
        int rows = privatePackageMapper.update(null, wrapper);
        if (rows > 0) {
            privatePackage.increaseRowVersion(operator, now.toInstant());
        }
        return rows > 0;
    }

    private static String modifierOf(PrivatePackageObject privatePackage) {
        String modifyBy = privatePackage.getModifyBy();
        return modifyBy == null || modifyBy.isBlank() ? privatePackage.getCallerService() : modifyBy;
    }

    private static Timestamp nowOf(PrivatePackageObject privatePackage) {
        return privatePackage.getModifyTime() == null ? new Timestamp(System.currentTimeMillis())
                : Timestamp.from(privatePackage.getModifyTime());
    }

}
