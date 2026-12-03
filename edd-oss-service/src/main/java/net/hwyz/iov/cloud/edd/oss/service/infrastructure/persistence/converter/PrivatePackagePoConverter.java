package net.hwyz.iov.cloud.edd.oss.service.infrastructure.persistence.converter;

import com.github.pagehelper.Page;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.aggregate.PrivatePackageObject;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageBusinessType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageFailureReason;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageStatus;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.StorageProvider;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.persistence.po.PrivatePackagePo;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 私有资源包 PO ↔ Domain 转换器（EDD-OSS-DSN-CR-005 §5）。
 * <p>
 * 时间契约：Domain 使用 {@link Instant}，PO 使用 {@link Date}。
 *
 * @author hwyz_leo
 */
public final class PrivatePackagePoConverter {

    private PrivatePackagePoConverter() {
    }

    /**
     * PO 转领域对象。
     *
     * @param po 持久化对象
     * @return 领域对象；入参为 null 时返回 null
     */
    public static PrivatePackageObject toDomain(PrivatePackagePo po) {
        if (po == null) {
            return null;
        }
        return PrivatePackageObject.restore(po.getId(), po.getObjectId(), toProvider(po.getProvider()), po.getRegion(),
                po.getBucketName(), po.getCallerService(), toBusinessType(po.getBusinessType()), po.getRequestId(),
                po.getObjectKey(), po.getContentType(), po.getDeclaredSize() == null ? 0L : po.getDeclaredSize(),
                po.getActualSize(), po.getDeclaredSha256(), po.getActualSha256(), po.getEtag(), toStatus(po.getStatus()),
                toFailureReason(po.getFailureReason()), toInstant(po.getAuthorizedAt()), toInstant(po.getUploadedAt()),
                toInstant(po.getExpiresAt()), toInstant(po.getReceivedAt()), toInstant(po.getDeleteTime()),
                po.getDeleteBy(), po.getRowVersion(), po.getCreateBy(), toInstant(po.getCreateTime()),
                po.getModifyBy(), toInstant(po.getModifyTime()));
    }

    /**
     * PO 列表转领域对象列表，并保留平台分页元数据。
     *
     * @param poList 持久化对象列表
     * @return 领域对象列表
     */
    public static List<PrivatePackageObject> toDomainList(List<PrivatePackagePo> poList) {
        List<PrivatePackageObject> domainList = new ArrayList<>(poList.size());
        for (PrivatePackagePo po : poList) {
            domainList.add(toDomain(po));
        }
        if (poList instanceof Page<?> sourcePage) {
            Page<PrivatePackageObject> targetPage = new Page<>(sourcePage.getPageNum(), sourcePage.getPageSize(),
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
     * @param privatePackage 领域对象
     * @return 持久化对象
     */
    public static PrivatePackagePo fromDomain(PrivatePackageObject privatePackage) {
        PrivatePackagePo po = PrivatePackagePo.builder()
                .id(privatePackage.getId())
                .objectId(privatePackage.getObjectId())
                .provider(privatePackage.getProvider().name())
                .region(privatePackage.getRegion())
                .bucketName(privatePackage.getBucketName())
                .callerService(privatePackage.getCallerService())
                .businessType(privatePackage.getBusinessType().name())
                .requestId(privatePackage.getRequestId())
                .objectKey(privatePackage.getObjectKey())
                .contentType(privatePackage.getContentType())
                .declaredSize(privatePackage.getDeclaredSize())
                .actualSize(privatePackage.getActualSize())
                .declaredSha256(privatePackage.getDeclaredSha256())
                .actualSha256(privatePackage.getActualSha256())
                .etag(privatePackage.getEtag())
                .status(privatePackage.getStatus().name())
                .failureReason(privatePackage.getFailureReason() == null ? null
                        : privatePackage.getFailureReason().name())
                .authorizedAt(toDate(privatePackage.getAuthorizedAt()))
                .uploadedAt(toDate(privatePackage.getUploadedAt()))
                .expiresAt(toDate(privatePackage.getExpiresAt()))
                .receivedAt(toDate(privatePackage.getReceivedAt()))
                .deleteTime(toDate(privatePackage.getDeleteTime()))
                .deleteBy(privatePackage.getDeleteBy())
                .build();
        po.setCreateBy(privatePackage.getCreateBy());
        po.setCreateTime(toDate(privatePackage.getCreateTime()));
        po.setModifyBy(privatePackage.getModifyBy());
        po.setModifyTime(toDate(privatePackage.getModifyTime()));
        po.setRowVersion(privatePackage.getRowVersion());
        po.setRowValid(Boolean.TRUE);
        return po;
    }

    private static StorageProvider toProvider(String provider) {
        return provider == null ? null : StorageProvider.valueOf(provider);
    }

    private static PrivatePackageBusinessType toBusinessType(String value) {
        return value == null ? null : PrivatePackageBusinessType.valueOf(value);
    }

    private static PrivatePackageStatus toStatus(String value) {
        return value == null ? null : PrivatePackageStatus.valueOf(value);
    }

    private static PrivatePackageFailureReason toFailureReason(String value) {
        return value == null ? null : PrivatePackageFailureReason.valueOf(value);
    }

    private static Instant toInstant(Date date) {
        return date == null ? null : date.toInstant();
    }

    private static Date toDate(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

}
