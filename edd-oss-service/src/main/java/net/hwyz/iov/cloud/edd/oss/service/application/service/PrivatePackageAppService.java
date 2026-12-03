package net.hwyz.iov.cloud.edd.oss.service.application.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd.CompletePrivatePackageUploadCmd;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd.GeneratePrivatePackageUploadCmd;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.query.PrivatePackageQuery;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.PrivatePackageDownloadUrlResult;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.PrivatePackageResult;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.PrivatePackageUploadResult;
import net.hwyz.iov.cloud.edd.oss.service.application.port.gateway.ObjectHeadMetadata;
import net.hwyz.iov.cloud.edd.oss.service.application.port.gateway.ObjectStorageGateway;
import net.hwyz.iov.cloud.edd.oss.service.common.exception.OssErrorCode;
import net.hwyz.iov.cloud.edd.oss.service.common.exception.OssException;
import net.hwyz.iov.cloud.edd.oss.service.domain.exception.PrivatePackageValidationException;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.aggregate.PrivatePackageObject;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageBusinessType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageFailureReason;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageStatus;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.StorageProvider;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.query.PrivatePackageSearchCriteria;
import net.hwyz.iov.cloud.edd.oss.service.domain.repository.PrivatePackageRepository;
import net.hwyz.iov.cloud.edd.oss.service.domain.service.PrivatePackageValidationPolicy;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.config.CosProperties;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.config.PrivatePackageProperties;
import net.hwyz.iov.cloud.framework.web.util.PageUtil;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * 私有资源包应用服务（EDD-OSS-DSN-CR-005 §8、§9）。
 * <p>
 * 授权与 complete 均以调用方身份隔离；只有 HEAD 核验通过后的条件更新才能产生
 * {@code UPLOADED}。预签名 URL 不落库、不写日志；COS 网络调用不持有数据库长事务。
 *
 * @author hwyz_leo
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PrivatePackageAppService {

    /**
     * 强制携带的 Content-Type 头
     */
    public static final String HEADER_CONTENT_TYPE = "Content-Type";
    /**
     * 强制签名的摘要元数据头
     */
    public static final String HEADER_SHA256 = "x-cos-meta-sha256";
    /**
     * 上传方法，固定 PUT
     */
    public static final String HTTP_METHOD_PUT = "PUT";

    private static final int GENERATE_ATTEMPTS = 2;
    private static final String UNKNOWN_OPERATOR = "unknown";

    private final PrivatePackageRepository privatePackageRepository;
    private final ObjectStorageGateway objectStorageGateway;
    private final CosProperties cosProperties;
    private final PrivatePackageProperties privatePackageProperties;

    /**
     * 申请私有资源包上传授权：参数校验 → requestId 幂等 → 签名 → 插入 AUTHORIZED（§8.1.1、§9.1）。
     *
     * @param cmd               申请命令
     * @param callerServiceName 调用方服务名
     * @return 上传参数
     */
    public PrivatePackageUploadResult generate(GeneratePrivatePackageUploadCmd cmd, String callerServiceName) {
        UploadDeclaration declaration = validate(cmd, callerServiceName);
        PrivatePackageUploadResult result = null;
        for (int attempt = 0; attempt < GENERATE_ATTEMPTS; attempt++) {
            Optional<PrivatePackageObject> existing = privatePackageRepository.findByRequest(
                    declaration.callerService(), declaration.businessType(), declaration.requestId());
            if (existing.isPresent()) {
                return reuseOrReject(existing.get(), declaration);
            }
            Instant now = Instant.now();
            Instant expiresAt = now.plusSeconds(declaration.ttlSeconds());
            String objectId = UUID.randomUUID().toString();
            String objectKey = PrivatePackageValidationPolicy.buildObjectKey(
                    privatePackageProperties.getKeyPrefix(), declaration.callerService(),
                    declaration.businessType(), now, objectId);
            // 签名失败不得插库；数据库插入失败不得返回 URL
            String uploadUrl = objectStorageGateway.generateUploadUrlWithMetadata(
                    privatePackageProperties.getBucket(), objectKey, declaration.contentType(),
                    declaration.sha256Hex(), expiresAt);
            PrivatePackageObject privatePackage = PrivatePackageObject.authorized(objectId,
                    StorageProvider.TENCENT_COS, cosProperties.getRegion(), privatePackageProperties.getBucket(),
                    declaration.callerService(), declaration.businessType(), declaration.requestId(), objectKey,
                    declaration.contentType(), declaration.sizeBytes(), declaration.sha256Hex(), expiresAt, now);
            try {
                privatePackageRepository.insert(privatePackage);
                result = toUploadResult(privatePackage, uploadUrl);
                log.info("创建私有资源包上传授权 objectId[{}] caller[{}] businessType[{}]", objectId,
                        declaration.callerService(), declaration.businessType());
                break;
            } catch (DuplicateKeyException duplicateKeyException) {
                log.warn("私有资源包唯一键冲突，重读幂等键 objectId[{}] caller[{}]", objectId,
                        declaration.callerService());
            }
        }
        if (result == null) {
            throw new OssException(OssErrorCode.INTERNAL_ERROR, "failed to create private package registration");
        }
        return result;
    }

    /**
     * 完成私有资源包上传：归属校验 → 首次受理时间 → 事务外 HEAD 核验 → 条件更新（§8.1.3、§9.2）。
     *
     * @param cmd 完成命令
     * @return 已核验的私有资源包
     */
    public PrivatePackageResult complete(CompletePrivatePackageUploadCmd cmd) {
        String callerService = requireCaller(cmd.getCallerService());
        PrivatePackageObject privatePackage = loadOwned(cmd.getObjectId(), callerService);
        Instant now = Instant.now();
        if (privatePackage.isUploaded()) {
            return toResult(privatePackage);
        }
        if (privatePackage.isFailed()) {
            throw failureException(privatePackage.getFailureReason());
        }
        if (privatePackage.isDeleted() || privatePackage.isExpired()) {
            throw new OssException(OssErrorCode.PRIVATE_PACKAGE_STATE_CONFLICT);
        }
        if (privatePackage.isUploadExpired(now)) {
            return expireThenThrow(privatePackage, callerService, now);
        }
        if (privatePackage.recordCompleteReceived(now)) {
            privatePackageRepository.recordCompleteReceived(privatePackage);
        }
        ObjectHeadMetadata metadata = objectStorageGateway.headObjectWithMetadata(
                privatePackage.getBucketName(), privatePackage.getObjectKey());
        if (metadata == null) {
            return failComplete(privatePackage, callerService, PrivatePackageFailureReason.OBJECT_NOT_FOUND,
                    null, null, null, now);
        }
        if (metadata.getContentLength() != privatePackage.getDeclaredSize()) {
            return failComplete(privatePackage, callerService, PrivatePackageFailureReason.SIZE_MISMATCH,
                    metadata.getContentLength(), metadata.getSha256Hex(), metadata.getEtag(), now);
        }
        if (!privatePackage.getContentType().equalsIgnoreCase(normalizeContentType(metadata.getContentType()))) {
            return failComplete(privatePackage, callerService, PrivatePackageFailureReason.CONTENT_TYPE_MISMATCH,
                    metadata.getContentLength(), metadata.getSha256Hex(), metadata.getEtag(), now);
        }
        if (metadata.getSha256Hex() == null
                || !privatePackage.getDeclaredSha256().equalsIgnoreCase(normalizeSha256(metadata.getSha256Hex()))) {
            return failComplete(privatePackage, callerService, PrivatePackageFailureReason.DIGEST_MISMATCH,
                    metadata.getContentLength(), metadata.getSha256Hex(), metadata.getEtag(), now);
        }
        if (privatePackage.isUploadExpired(now)) {
            return expireThenThrow(privatePackage, callerService, now);
        }
        privatePackage.markUploaded(metadata.getContentLength(), metadata.getSha256Hex(), metadata.getEtag(),
                metadata.getContentType(), now);
        if (privatePackageRepository.updateAuthorizedToUploaded(privatePackage)) {
            log.info("私有资源包上传核验成功 objectId[{}] caller[{}]", privatePackage.getObjectId(), callerService);
            return toResult(privatePackage);
        }
        return resolveAfterConditionFailure(cmd.getObjectId(), callerService);
    }

    /**
     * 查询登记事实（Service 通道）；过期的 AUTHORIZED 记录先惰性转为 EXPIRED（§8.1.2、§9.3）。
     *
     * @param objectId          对象标识
     * @param callerServiceName 调用方服务名
     * @return 登记事实
     */
    public PrivatePackageResult detail(String objectId, String callerServiceName) {
        String callerService = requireCaller(callerServiceName);
        PrivatePackageObject privatePackage = loadOwned(objectId, callerService);
        return lazyExpire(privatePackage, callerService);
    }

    /**
     * 查询登记事实（MPT 管理通道），返回管理审计字段。
     *
     * @param objectId 对象标识
     * @return 登记事实
     */
    public PrivatePackageResult managementDetail(String objectId) {
        PrivatePackageObject privatePackage = load(objectId);
        return lazyExpire(privatePackage, null);
    }

    /**
     * 申请短期下载地址：仅本人 UPLOADED 对象可申请（§8.1.4）。
     *
     * @param objectId          对象标识
     * @param callerServiceName 调用方服务名
     * @return 下载地址
     */
    public PrivatePackageDownloadUrlResult downloadUrl(String objectId, String callerServiceName) {
        String callerService = requireCaller(callerServiceName);
        PrivatePackageObject privatePackage = loadOwned(objectId, callerService);
        return signDownloadUrl(privatePackage);
    }

    /**
     * 申请短期下载地址（MPT 管理通道）：仅 UPLOADED 对象可申请。
     *
     * @param objectId 对象标识
     * @return 下载地址
     */
    public PrivatePackageDownloadUrlResult managementDownloadUrl(String objectId) {
        return signDownloadUrl(load(objectId));
    }

    /**
     * 调用方隔离的数据库分页查询（Service 通道，§8.1.5）。
     *
     * @param query 查询条件（callerService 由服务端注入）
     * @return 私有资源包列表
     */
    public List<PrivatePackageResult> search(PrivatePackageQuery query) {
        String callerService = requireCaller(query.getCallerService());
        if (query.getBeginTime() != null && query.getEndTime() != null
                && !query.getEndTime().isAfter(query.getBeginTime())) {
            throw new OssException(OssErrorCode.PARAMETER_INVALID, "endTime must be greater than beginTime");
        }
        PrivatePackageSearchCriteria criteria = PrivatePackageSearchCriteria.builder()
                .callerService(callerService)
                .businessType(parseBusinessType(query.getBusinessType()))
                .status(parseStatus(query.getStatus()))
                .beginTime(query.getBeginTime())
                .endTime(query.getEndTime())
                .excludeDeleted(false)
                .build();
        return PageUtil.convert(privatePackageRepository.search(criteria), this::toResult);
    }

    /**
     * MPT 管理端数据库分页查询（§8.2）；缺省排除 DELETED。
     *
     * @param query 查询条件
     * @return 私有资源包列表
     */
    public List<PrivatePackageResult> managementSearch(PrivatePackageQuery query) {
        if (query.getBeginTime() != null && query.getEndTime() != null
                && !query.getEndTime().isAfter(query.getBeginTime())) {
            throw new OssException(OssErrorCode.PARAMETER_INVALID, "authorizedEndTime must be greater than "
                    + "authorizedBeginTime");
        }
        PrivatePackageStatus status = parseStatus(query.getStatus());
        PrivatePackageSearchCriteria criteria = PrivatePackageSearchCriteria.builder()
                .callerService(blankToNull(query.getCallerService()))
                .businessType(parseBusinessType(query.getBusinessType()))
                .status(status)
                .objectKey(blankToNull(query.getObjectKey()))
                .requestId(blankToNull(query.getRequestId()))
                .beginTime(query.getBeginTime())
                .endTime(query.getEndTime())
                .excludeDeleted(status == null || status != PrivatePackageStatus.DELETED)
                .build();
        return PageUtil.convert(privatePackageRepository.search(criteria), this::toResult);
    }

    /**
     * 管理端删除：先删 COS 对象，成功后条件更新 DELETED（§8.2、§9.3）。
     * <p>
     * 仅 AUTHORIZED/UPLOADED 可删除；DELETED 重复删除幂等成功；COS 删除失败保持原状态。
     *
     * @param objectId 对象标识
     * @param operator 操作人
     */
    public void delete(String objectId, String operator) {
        PrivatePackageObject privatePackage = load(objectId);
        if (privatePackage.isDeleted()) {
            return;
        }
        if (!privatePackage.isAuthorized() && !privatePackage.isUploaded()) {
            throw new OssException(OssErrorCode.PRIVATE_PACKAGE_STATE_CONFLICT);
        }
        String actualOperator = operator == null || operator.isBlank() ? UNKNOWN_OPERATOR : operator;
        objectStorageGateway.deleteObject(privatePackage.getBucketName(), privatePackage.getObjectKey());
        boolean wasAuthorized = privatePackage.isAuthorized();
        privatePackage.markDeleted(actualOperator, Instant.now());
        boolean updated = wasAuthorized
                ? privatePackageRepository.updateAuthorizedToDeleted(privatePackage)
                : privatePackageRepository.updateUploadedToDeleted(privatePackage);
        if (updated) {
            log.info("私有资源包删除成功 objectId[{}] operator[{}] 原状态[{}]", objectId, actualOperator,
                    wasAuthorized ? PrivatePackageStatus.AUTHORIZED : PrivatePackageStatus.UPLOADED);
            return;
        }
        PrivatePackageObject latest = load(objectId);
        if (latest.isDeleted()) {
            return;
        }
        throw new OssException(OssErrorCode.CONCURRENT_CONFLICT);
    }

    /**
     * 小批量将到期 AUTHORIZED 记录转为 EXPIRED（§9.3）。
     *
     * @param now 当前时间
     * @return 更新行数
     */
    public int expireAuthorizedBatch(Instant now) {
        int batchSize = privatePackageProperties.getExpirationScanBatchSize();
        int expired = privatePackageRepository.expireAuthorizedBatch(now, batchSize);
        if (expired > 0) {
            log.info("私有资源包过期扫描完成，本批更新[{}]条", expired);
        }
        return expired;
    }

    /**
     * 将领域对象转换为应用层结果。
     *
     * @param privatePackage 领域对象
     * @return 应用层结果
     */
    public PrivatePackageResult toResult(PrivatePackageObject privatePackage) {
        return PrivatePackageResult.builder()
                .objectId(privatePackage.getObjectId())
                .businessType(privatePackage.getBusinessType() == null ? null
                        : privatePackage.getBusinessType().name())
                .callerService(privatePackage.getCallerService())
                .requestId(privatePackage.getRequestId())
                .objectKey(privatePackage.getObjectKey())
                .contentType(privatePackage.getContentType())
                .sizeBytes(privatePackage.getDeclaredSize())
                .actualSizeBytes(privatePackage.getActualSize())
                .sha256Hex(privatePackage.getDeclaredSha256())
                .actualSha256Hex(privatePackage.getActualSha256())
                .etag(privatePackage.getEtag())
                .status(privatePackage.getStatus() == null ? null : privatePackage.getStatus().name())
                .failureReason(privatePackage.getFailureReason() == null ? null
                        : privatePackage.getFailureReason().name())
                .authorizedAt(privatePackage.getAuthorizedAt())
                .uploadedAt(privatePackage.getUploadedAt())
                .expiresAt(privatePackage.getExpiresAt())
                .receivedAt(privatePackage.getReceivedAt())
                .deleteTime(privatePackage.getDeleteTime())
                .deleteBy(privatePackage.getDeleteBy())
                .build();
    }

    private PrivatePackageDownloadUrlResult signDownloadUrl(PrivatePackageObject privatePackage) {
        if (!privatePackage.isUploaded()) {
            throw new OssException(OssErrorCode.PRIVATE_PACKAGE_STATE_CONFLICT);
        }
        Instant expiresAt = Instant.now().plusSeconds(privatePackageProperties.getDownloadExpirationSeconds());
        String downloadUrl = objectStorageGateway.generateDownloadUrl(privatePackage.getBucketName(),
                privatePackage.getObjectKey(), expiresAt);
        log.info("签发私有资源包短期下载地址 objectId[{}]", privatePackage.getObjectId());
        return PrivatePackageDownloadUrlResult.builder()
                .objectId(privatePackage.getObjectId())
                .downloadUrl(downloadUrl)
                .expiresAt(expiresAt)
                .build();
    }

    private PrivatePackageResult lazyExpire(PrivatePackageObject privatePackage, String callerService) {
        Instant now = Instant.now();
        if (privatePackage.isUploadExpired(now)) {
            privatePackage.markExpired(now);
            if (!privatePackageRepository.updateAuthorizedToExpired(privatePackage)) {
                PrivatePackageObject latest = callerService == null ? load(privatePackage.getObjectId())
                        : loadOwned(privatePackage.getObjectId(), callerService);
                return toResult(latest);
            }
            log.info("私有资源包授权已过期 objectId[{}]", privatePackage.getObjectId());
        }
        return toResult(privatePackage);
    }

    private UploadDeclaration validate(GeneratePrivatePackageUploadCmd cmd, String callerServiceName) {
        try {
            String callerService = PrivatePackageValidationPolicy.validateCallerService(callerServiceName);
            PrivatePackageBusinessType businessType = PrivatePackageValidationPolicy.validateBusinessType(
                    cmd.getBusinessType(), privatePackageProperties.getAllowedBusinessTypes());
            String requestId = PrivatePackageValidationPolicy.validateRequestId(cmd.getRequestId());
            String contentType = PrivatePackageValidationPolicy.validateContentType(cmd.getContentType(),
                    privatePackageProperties.getAllowedContentTypes());
            long sizeBytes = PrivatePackageValidationPolicy.validateDeclaredSize(cmd.getSizeBytes(),
                    privatePackageProperties.getMaxSizeBytes());
            String sha256Hex = PrivatePackageValidationPolicy.validateSha256(cmd.getSha256Hex());
            int ttlSeconds = PrivatePackageValidationPolicy.resolveTtlSeconds(cmd.getTtlSeconds(),
                    privatePackageProperties.getUploadExpirationSeconds(),
                    privatePackageProperties.getMaxUploadExpirationSeconds());
            return new UploadDeclaration(callerService, businessType, requestId, contentType, sizeBytes, sha256Hex,
                    ttlSeconds);
        } catch (PrivatePackageValidationException exception) {
            throw mapValidationFailure(exception);
        }
    }

    private PrivatePackageUploadResult reuseOrReject(PrivatePackageObject existing,
                                                     UploadDeclaration declaration) {
        long effectiveTtlSeconds = Duration.between(existing.getAuthorizedAt(), existing.getExpiresAt()).getSeconds();
        boolean sameDeclaration = Objects.equals(existing.getBusinessType(), declaration.businessType())
                && Objects.equals(existing.getContentType(), declaration.contentType())
                && existing.getDeclaredSize() == declaration.sizeBytes()
                && Objects.equals(existing.getDeclaredSha256(), declaration.sha256Hex())
                && effectiveTtlSeconds == declaration.ttlSeconds();
        if (!sameDeclaration) {
            log.warn("私有资源包幂等键参数冲突 objectId[{}] caller[{}] requestId[{}]", existing.getObjectId(),
                    declaration.callerService(), declaration.requestId());
            throw new OssException(OssErrorCode.PRIVATE_PACKAGE_IDEMPOTENCY_CONFLICT);
        }
        if (!existing.isAuthorized()) {
            throw new OssException(OssErrorCode.PRIVATE_PACKAGE_STATE_CONFLICT);
        }
        Instant now = Instant.now();
        if (existing.isUploadExpired(now)) {
            existing.markExpired(now);
            privatePackageRepository.updateAuthorizedToExpired(existing);
            throw new OssException(OssErrorCode.PRIVATE_PACKAGE_STATE_CONFLICT);
        }
        String uploadUrl = objectStorageGateway.generateUploadUrlWithMetadata(existing.getBucketName(),
                existing.getObjectKey(), existing.getContentType(), existing.getDeclaredSha256(),
                existing.getExpiresAt());
        log.info("复用私有资源包上传授权 objectId[{}] caller[{}] requestId[{}]", existing.getObjectId(),
                declaration.callerService(), declaration.requestId());
        return toUploadResult(existing, uploadUrl);
    }

    private PrivatePackageUploadResult toUploadResult(PrivatePackageObject privatePackage, String uploadUrl) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put(HEADER_CONTENT_TYPE, privatePackage.getContentType());
        headers.put(HEADER_SHA256, privatePackage.getDeclaredSha256());
        return PrivatePackageUploadResult.builder()
                .objectId(privatePackage.getObjectId())
                .objectKey(privatePackage.getObjectKey())
                .uploadUrl(uploadUrl)
                .httpMethod(HTTP_METHOD_PUT)
                .headers(headers)
                .expiresAt(privatePackage.getExpiresAt())
                .maxSizeBytes(privatePackageProperties.getMaxSizeBytes())
                .build();
    }

    /**
     * 确定性核验失败：条件更新 FAILED 后返回对应 422；并发成功则以最新事实为准。
     */
    private PrivatePackageResult failComplete(PrivatePackageObject privatePackage, String callerService,
                                              PrivatePackageFailureReason reason, Long observedSize,
                                              String observedSha256, String observedEtag, Instant now) {
        if (privatePackage.isUploadExpired(now)) {
            return expireThenThrow(privatePackage, callerService, now);
        }
        privatePackage.markFailed(reason, observedSize, observedSha256, observedEtag, now);
        if (privatePackageRepository.updateAuthorizedToFailed(privatePackage)) {
            log.warn("私有资源包核验失败 objectId[{}] caller[{}] reason[{}]", privatePackage.getObjectId(),
                    callerService, reason);
            throw failureException(reason);
        }
        PrivatePackageObject latest = loadOwned(privatePackage.getObjectId(), callerService);
        if (latest.isUploaded()) {
            return toResult(latest);
        }
        if (latest.isFailed()) {
            throw failureException(latest.getFailureReason());
        }
        throw new OssException(OssErrorCode.PRIVATE_PACKAGE_STATE_CONFLICT);
    }

    /**
     * 惰性过期：条件更新 EXPIRED 后抛状态冲突；并发完成成功则返回 UPLOADED 事实。
     */
    private PrivatePackageResult expireThenThrow(PrivatePackageObject privatePackage, String callerService,
                                                 Instant now) {
        privatePackage.markExpired(now);
        if (!privatePackageRepository.updateAuthorizedToExpired(privatePackage)) {
            PrivatePackageObject latest = loadOwned(privatePackage.getObjectId(), callerService);
            if (latest.isUploaded()) {
                return toResult(latest);
            }
            if (latest.isFailed()) {
                throw failureException(latest.getFailureReason());
            }
        }
        log.info("私有资源包授权已过期 objectId[{}] caller[{}]", privatePackage.getObjectId(), callerService);
        throw new OssException(OssErrorCode.PRIVATE_PACKAGE_STATE_CONFLICT);
    }

    /**
     * 条件更新失败后重读：已 UPLOADED 按幂等返回，FAILED 返回原确定性失败。
     */
    private PrivatePackageResult resolveAfterConditionFailure(String objectId, String callerService) {
        PrivatePackageObject latest = loadOwned(objectId, callerService);
        if (latest.isUploaded()) {
            return toResult(latest);
        }
        if (latest.isFailed()) {
            throw failureException(latest.getFailureReason());
        }
        throw new OssException(OssErrorCode.PRIVATE_PACKAGE_STATE_CONFLICT);
    }

    private PrivatePackageObject load(String objectId) {
        return privatePackageRepository.findByObjectId(objectId)
                .orElseThrow(() -> new OssException(OssErrorCode.PRIVATE_PACKAGE_NOT_FOUND));
    }

    private PrivatePackageObject loadOwned(String objectId, String callerService) {
        PrivatePackageObject privatePackage = load(objectId);
        if (!privatePackage.belongsTo(callerService)) {
            log.warn("私有资源包[{}]不属于调用方[{}]", objectId, callerService);
            throw new OssException(OssErrorCode.PRIVATE_PACKAGE_NOT_OWNER);
        }
        return privatePackage;
    }

    private String requireCaller(String callerServiceName) {
        if (callerServiceName == null || callerServiceName.isBlank()) {
            throw new OssException(OssErrorCode.INVALID_TOKEN);
        }
        try {
            return PrivatePackageValidationPolicy.validateCallerService(callerServiceName);
        } catch (PrivatePackageValidationException exception) {
            throw new OssException(OssErrorCode.PARAMETER_INVALID, "invalid caller service name");
        }
    }

    private PrivatePackageBusinessType parseBusinessType(String businessType) {
        if (businessType == null || businessType.isBlank()) {
            return null;
        }
        return PrivatePackageBusinessType.fromValue(businessType)
                .orElseThrow(() -> new OssException(OssErrorCode.PARAMETER_INVALID, "unsupported business type"));
    }

    private PrivatePackageStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return PrivatePackageStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new OssException(OssErrorCode.PARAMETER_INVALID, "unsupported private package status");
        }
    }

    private static OssException mapValidationFailure(PrivatePackageValidationException exception) {
        return switch (exception.getFailure()) {
            case INVALID_CALLER, INVALID_REQUEST_ID -> new OssException(OssErrorCode.PARAMETER_INVALID,
                    exception.getMessage());
            case INVALID_BUSINESS_TYPE -> new OssException(OssErrorCode.PRIVATE_PACKAGE_BUSINESS_TYPE_INVALID,
                    exception.getMessage());
            case UNSUPPORTED_CONTENT_TYPE -> new OssException(
                    OssErrorCode.PRIVATE_PACKAGE_UNSUPPORTED_CONTENT_TYPE, exception.getMessage());
            case INVALID_SIZE -> new OssException(OssErrorCode.PRIVATE_PACKAGE_INVALID_DECLARED_SIZE,
                    exception.getMessage());
            case INVALID_SHA256 -> new OssException(OssErrorCode.PRIVATE_PACKAGE_INVALID_SHA256,
                    exception.getMessage());
            case INVALID_TTL -> new OssException(OssErrorCode.PRIVATE_PACKAGE_INVALID_TTL, exception.getMessage());
        };
    }

    private static OssException failureException(PrivatePackageFailureReason reason) {
        if (reason == null) {
            return new OssException(OssErrorCode.PRIVATE_PACKAGE_STATE_CONFLICT);
        }
        return switch (reason) {
            case OBJECT_NOT_FOUND -> new OssException(OssErrorCode.PRIVATE_PACKAGE_OBJECT_MISSING);
            case SIZE_MISMATCH -> new OssException(OssErrorCode.PRIVATE_PACKAGE_SIZE_MISMATCH);
            case CONTENT_TYPE_MISMATCH -> new OssException(OssErrorCode.PRIVATE_PACKAGE_CONTENT_TYPE_MISMATCH);
            case DIGEST_MISMATCH -> new OssException(OssErrorCode.PRIVATE_PACKAGE_DIGEST_MISMATCH);
        };
    }

    private static String normalizeSha256(String sha256) {
        return sha256 == null ? null : sha256.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeContentType(String contentType) {
        if (contentType == null) {
            return null;
        }
        int parameterIndex = contentType.indexOf(';');
        String value = parameterIndex >= 0 ? contentType.substring(0, parameterIndex) : contentType;
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /**
     * 规范化后的上传申请声明
     */
    private record UploadDeclaration(String callerService, PrivatePackageBusinessType businessType,
                                     String requestId, String contentType, long sizeBytes, String sha256Hex,
                                     int ttlSeconds) {
    }

}
