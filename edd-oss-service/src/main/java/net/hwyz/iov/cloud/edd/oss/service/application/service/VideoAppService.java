package net.hwyz.iov.cloud.edd.oss.service.application.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd.CompleteVideoUploadCmd;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd.GenerateVideoUploadCmd;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.query.VideoObjectQuery;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.VideoObjectResult;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.VideoUploadResult;
import net.hwyz.iov.cloud.edd.oss.service.application.port.gateway.ObjectStorageGateway;
import net.hwyz.iov.cloud.edd.oss.service.common.exception.OssErrorCode;
import net.hwyz.iov.cloud.edd.oss.service.common.exception.OssException;
import net.hwyz.iov.cloud.edd.oss.service.domain.exception.VideoValidationException;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.aggregate.VideoObject;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.ImageMimeType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.ObjectAccessPermission;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.StorageProvider;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoMimeType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoStatus;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.query.VideoObjectSearchCriteria;
import net.hwyz.iov.cloud.edd.oss.service.domain.repository.VideoObjectRepository;
import net.hwyz.iov.cloud.edd.oss.service.domain.service.VideoValidationPolicy;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.config.CosProperties;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.config.VideoProperties;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.gateway.cos.CosObjectMetadata;
import net.hwyz.iov.cloud.framework.web.util.PageUtil;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 视频对象应用服务（EDD-OSS-DSN-CR-004 §8、§9）。
 * <p>
 * 授权与 complete 均以调用方身份隔离；只有 HEAD 核验通过后的条件更新才能产生
 * {@code UPLOADED}。预签名 URL 不落库、不写日志；COS 网络调用不持有数据库长事务。
 *
 * @author hwyz_leo
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VideoAppService {

    /**
     * 本期固定 PUT 直传，为分片上传预留扩展位
     */
    public static final String UPLOAD_MODE_PUT = "PUT";

    private static final int GENERATE_ATTEMPTS = 2;
    private static final String UNKNOWN_OPERATOR = "unknown";

    private final VideoObjectRepository videoObjectRepository;
    private final ObjectStorageGateway objectStorageGateway;
    private final CosProperties cosProperties;
    private final VideoProperties videoProperties;

    /**
     * 申请视频上传授权：参数校验 → 生成对象键 → 签名 → 插入 PENDING（§9.1）。
     *
     * @param cmd               申请命令
     * @param callerServiceName 调用方服务名
     * @return 上传参数
     */
    public VideoUploadResult generate(GenerateVideoUploadCmd cmd, String callerServiceName) {
        UploadDeclaration declaration = validate(cmd, callerServiceName);
        String bucket = cosProperties.getBucket();
        VideoUploadResult result = null;
        for (int attempt = 0; attempt < GENERATE_ATTEMPTS; attempt++) {
            Instant now = Instant.now();
            Instant expireTime = now.plusSeconds(videoProperties.getUploadExpirationSeconds());
            String objectId = UUID.randomUUID().toString();
            String objectKey = VideoValidationPolicy.buildVideoObjectKey(declaration.serviceName(), objectId,
                    declaration.contentType());
            String coverObjectKey = declaration.coverContentType() == null ? null
                    : VideoValidationPolicy.buildCoverObjectKey(declaration.serviceName(), objectId,
                    declaration.coverContentType());
            // 签名失败不得插库；数据库失败不得返回 URL
            String uploadUrl = objectStorageGateway.generateUploadUrl(bucket, objectKey,
                    declaration.contentType().getValue(), expireTime);
            String coverUploadUrl = coverObjectKey == null ? null
                    : objectStorageGateway.generateUploadUrl(bucket, coverObjectKey,
                    declaration.coverContentType().getValue(), expireTime);
            VideoObject videoObject = VideoObject.pending(objectId, StorageProvider.TENCENT_COS,
                    cosProperties.getRegion(), bucket, objectKey, declaration.serviceName(),
                    declaration.originalFilename(),
                    declaration.contentType(), declaration.size(), ObjectAccessPermission.PUBLIC_READ_PRIVATE_WRITE,
                    expireTime, coverObjectKey, declaration.coverContentType(), declaration.serviceName(), now);
            try {
                videoObjectRepository.insert(videoObject);
                result = toUploadResult(videoObject, uploadUrl, coverUploadUrl);
                log.info("创建视频对象上传任务 objectId[{}] serviceName[{}] cover[{}]", objectId,
                        declaration.serviceName(), coverObjectKey != null);
                break;
            } catch (DuplicateKeyException duplicateKeyException) {
                log.warn("视频对象唯一键冲突，重试生成 objectId[{}] serviceName[{}]", objectId,
                        declaration.serviceName());
            }
        }
        if (result == null) {
            throw new OssException(OssErrorCode.INTERNAL_ERROR, "failed to create video upload task");
        }
        return result;
    }

    /**
     * 完成视频上传：归属/状态校验 → HEAD 视频（及可选封面）核验 → 条件更新（§9.2）。
     * <p>
     * 确定性核验失败删除非法对象并保持 PENDING；存储临时故障不伪造成功，可用原 objectId 重试。
     *
     * @param cmd 完成命令
     * @return 已核验的视频对象
     */
    public VideoObjectResult complete(CompleteVideoUploadCmd cmd) {
        String callerService = requireCaller(cmd.getCallerService());
        VideoObject videoObject = loadOwned(cmd.getObjectId(), callerService);
        Instant now = Instant.now();
        if (videoObject.isDeleted()) {
            throw new OssException(OssErrorCode.VIDEO_STATE_CONFLICT);
        }
        if (videoObject.isUploaded()) {
            return toResult(videoObject);
        }
        if (videoObject.isExpired(now)) {
            throw new OssException(OssErrorCode.VIDEO_UPLOAD_EXPIRED);
        }
        CosObjectMetadata metadata = objectStorageGateway.headObject(videoObject.getBucketName(),
                videoObject.getObjectKey());
        if (metadata == null) {
            log.warn("视频对象尚未上传 objectId[{}] bucket[{}] key[{}]", videoObject.getObjectId(),
                    videoObject.getBucketName(), videoObject.getObjectKey());
            throw new OssException(OssErrorCode.VIDEO_NOT_UPLOADED);
        }
        VideoMimeType actualContentType;
        try {
            VideoValidationPolicy.validateActualSize(metadata.getContentLength(), videoProperties.getMaxSizeBytes());
            actualContentType = VideoValidationPolicy.validateActualContentType(
                    videoObject.getDeclaredContentType(), metadata.getContentType());
        } catch (VideoValidationException exception) {
            deleteInvalidObjects(videoObject);
            throw mapValidationFailure(exception);
        }
        ImageMimeType actualCoverContentType = null;
        Long actualCoverSize = null;
        String actualCoverEtag = null;
        if (videoObject.hasCover()) {
            CosObjectMetadata coverMetadata = objectStorageGateway.headObject(videoObject.getBucketName(),
                    videoObject.getCoverObjectKey());
            if (coverMetadata == null) {
                log.warn("视频封面对象尚未上传 objectId[{}] coverKey[{}]", videoObject.getObjectId(),
                        videoObject.getCoverObjectKey());
                deleteInvalidObjects(videoObject);
                throw new OssException(OssErrorCode.VIDEO_COVER_INVALID_ACTUAL);
            }
            try {
                actualCoverContentType = VideoValidationPolicy.validateActualCover(
                        videoObject.getCoverContentType(), coverMetadata.getContentType(),
                        coverMetadata.getContentLength(), videoProperties.getCoverMaxSizeBytes());
            } catch (VideoValidationException exception) {
                deleteInvalidObjects(videoObject);
                throw mapValidationFailure(exception);
            }
            actualCoverSize = coverMetadata.getContentLength();
            actualCoverEtag = coverMetadata.getEtag();
        }
        if (videoObject.isExpired(Instant.now())) {
            throw new OssException(OssErrorCode.VIDEO_UPLOAD_EXPIRED);
        }
        String operator = resolveOperator(cmd.getOperator(), callerService);
        videoObject.markUploaded(actualContentType, metadata.getContentLength(), metadata.getEtag(),
                actualCoverContentType, actualCoverSize, actualCoverEtag, operator, Instant.now());
        if (videoObjectRepository.updatePendingToUploaded(videoObject)) {
            log.info("视频对象上传核验成功 objectId[{}] serviceName[{}]", videoObject.getObjectId(), callerService);
            return toResult(videoObject);
        }
        VideoObject latest = loadOwned(cmd.getObjectId(), callerService);
        if (latest.isUploaded()) {
            return toResult(latest);
        }
        if (latest.isDeleted()) {
            throw new OssException(OssErrorCode.VIDEO_STATE_CONFLICT);
        }
        throw new OssException(OssErrorCode.CONCURRENT_CONFLICT);
    }

    /**
     * 查询视频对象详情（MPT 管理接口）。
     *
     * @param objectId 对象标识
     * @return 视频对象
     */
    public VideoObjectResult detail(String objectId) {
        return toResult(videoObjectRepository.findByObjectId(objectId)
                .orElseThrow(() -> new OssException(OssErrorCode.VIDEO_NOT_FOUND)));
    }

    /**
     * 数据库物理分页查询（分页由平台分页插件驱动）。
     *
     * @param query 查询条件
     * @return 视频对象列表
     */
    public List<VideoObjectResult> search(VideoObjectQuery query) {
        if (query.getUploadBeginTime() != null && query.getUploadEndTime() != null
                && query.getUploadEndTime().isBefore(query.getUploadBeginTime())) {
            throw new OssException(OssErrorCode.PARAMETER_INVALID, "uploadEndTime must not be before uploadBeginTime");
        }
        VideoObjectSearchCriteria criteria = VideoObjectSearchCriteria.builder()
                .serviceName(blankToNull(query.getServiceName()))
                .status(parseStatus(query.getStatus()))
                .contentType(blankToNull(query.getContentType()))
                .objectKey(blankToNull(query.getObjectKey()))
                .originalFilenamePrefix(blankToNull(query.getOriginalFilename()))
                .uploadBeginTime(query.getUploadBeginTime())
                .uploadEndTime(query.getUploadEndTime())
                .build();
        List<VideoObject> videoObjects = videoObjectRepository.search(criteria);
        return PageUtil.convert(videoObjects, this::toResult);
    }

    /**
     * 删除视频对象：先删 COS 对象（及封面），成功后条件更新 DELETED（§9.3）。
     * <p>
     * UPLOADED/PENDING 均可删除；DELETED 重复删除幂等成功；COS 删除失败保持原状态。
     *
     * @param objectId 对象标识
     * @param operator 操作人
     */
    public void delete(String objectId, String operator) {
        VideoObject videoObject = videoObjectRepository.findByObjectId(objectId)
                .orElseThrow(() -> new OssException(OssErrorCode.VIDEO_NOT_FOUND));
        if (videoObject.isDeleted()) {
            return;
        }
        String actualOperator = operator == null || operator.isBlank() ? UNKNOWN_OPERATOR : operator;
        objectStorageGateway.deleteObject(videoObject.getBucketName(), videoObject.getObjectKey());
        if (videoObject.hasCover()) {
            objectStorageGateway.deleteObject(videoObject.getBucketName(), videoObject.getCoverObjectKey());
        }
        boolean wasPending = videoObject.isPending();
        videoObject.markDeleted(actualOperator, Instant.now());
        boolean updated = wasPending
                ? videoObjectRepository.updatePendingToDeleted(videoObject)
                : videoObjectRepository.updateUploadedToDeleted(videoObject);
        if (updated) {
            log.info("视频对象删除成功 objectId[{}] operator[{}] 原状态[{}]", objectId, actualOperator,
                    wasPending ? VideoStatus.PENDING : VideoStatus.UPLOADED);
            return;
        }
        VideoObject latest = videoObjectRepository.findByObjectId(objectId)
                .orElseThrow(() -> new OssException(OssErrorCode.VIDEO_NOT_FOUND));
        if (latest.isDeleted()) {
            return;
        }
        throw new OssException(OssErrorCode.CONCURRENT_CONFLICT);
    }

    /**
     * 将领域对象转换为应用层结果。
     *
     * @param videoObject 领域对象
     * @return 应用层结果
     */
    public VideoObjectResult toResult(VideoObject videoObject) {
        boolean uploaded = videoObject.isUploaded();
        return VideoObjectResult.builder()
                .objectId(videoObject.getObjectId())
                .serviceName(videoObject.getServiceName())
                .originalFilename(videoObject.getOriginalFilename())
                .objectKey(videoObject.getObjectKey())
                .provider(videoObject.getProvider().name())
                .region(videoObject.getRegion())
                .bucketName(videoObject.getBucketName())
                .permission(videoObject.getPermission().name())
                .declaredContentType(videoObject.getDeclaredContentType())
                .declaredSize(videoObject.getDeclaredSize())
                .actualContentType(videoObject.getActualContentType())
                .actualSize(videoObject.getActualSize())
                .etag(videoObject.getEtag())
                .accessUrl(uploaded ? objectStorageGateway.buildPublicUrl(videoObject.getRegion(),
                        videoObject.getBucketName(), videoObject.getObjectKey()) : null)
                .coverObjectKey(videoObject.getCoverObjectKey())
                .coverContentType(videoObject.getCoverContentType())
                .coverSize(videoObject.getCoverSize())
                .coverEtag(videoObject.getCoverEtag())
                .coverAccessUrl(uploaded && videoObject.hasCover()
                        ? objectStorageGateway.buildPublicUrl(videoObject.getRegion(), videoObject.getBucketName(),
                        videoObject.getCoverObjectKey()) : null)
                .status(videoObject.getStatus())
                .expireTime(videoObject.getExpireTime())
                .uploadTime(videoObject.getUploadTime())
                .deleteTime(videoObject.getDeleteTime())
                .deleteBy(videoObject.getDeleteBy())
                .createBy(videoObject.getCreateBy())
                .createTime(videoObject.getCreateTime())
                .modifyBy(videoObject.getModifyBy())
                .modifyTime(videoObject.getModifyTime())
                .build();
    }

    private UploadDeclaration validate(GenerateVideoUploadCmd cmd, String callerServiceName) {
        try {
            String serviceName = VideoValidationPolicy.validateServiceName(callerServiceName);
            VideoMimeType contentType = VideoValidationPolicy.validateGenerate(cmd.getOriginalFilename(),
                    cmd.getContentType(), cmd.getSize(), videoProperties.getMaxSizeBytes());
            boolean coverDeclared = cmd.getCoverOriginalFilename() != null || cmd.getCoverContentType() != null
                    || cmd.getCoverSize() != null;
            ImageMimeType coverContentType = null;
            if (coverDeclared) {
                coverContentType = VideoValidationPolicy.validateCover(cmd.getCoverOriginalFilename(),
                        cmd.getCoverContentType(), cmd.getCoverSize(), videoProperties.getCoverMaxSizeBytes());
            }
            return new UploadDeclaration(serviceName, cmd.getOriginalFilename(), contentType, cmd.getSize(),
                    coverContentType);
        } catch (VideoValidationException exception) {
            throw mapValidationFailure(exception);
        }
    }

    private VideoUploadResult toUploadResult(VideoObject videoObject, String uploadUrl, String coverUploadUrl) {
        return VideoUploadResult.builder()
                .objectId(videoObject.getObjectId())
                .objectKey(videoObject.getObjectKey())
                .uploadUrl(uploadUrl)
                .coverObjectKey(videoObject.getCoverObjectKey())
                .coverUploadUrl(coverUploadUrl)
                .uploadMode(UPLOAD_MODE_PUT)
                .expiresAt(videoObject.getExpireTime())
                .maxSizeBytes(videoProperties.getMaxSizeBytes())
                .build();
    }

    /**
     * 删除核验失败视频后保留 PENDING；删除失败按存储故障返回，不伪造成功。
     */
    private void deleteInvalidObjects(VideoObject videoObject) {
        try {
            objectStorageGateway.deleteObject(videoObject.getBucketName(), videoObject.getObjectKey());
            if (videoObject.hasCover()) {
                objectStorageGateway.deleteObject(videoObject.getBucketName(), videoObject.getCoverObjectKey());
            }
        } catch (RuntimeException exception) {
            log.error("非法视频对象删除失败 objectId[{}]", videoObject.getObjectId(), exception);
            throw new OssException(OssErrorCode.STORAGE_ERROR, "failed to delete invalid video object", exception);
        }
    }

    private VideoObject loadOwned(String objectId, String callerService) {
        VideoObject videoObject = videoObjectRepository.findByObjectId(objectId)
                .orElseThrow(() -> new OssException(OssErrorCode.VIDEO_NOT_FOUND));
        if (!videoObject.belongsTo(callerService)) {
            log.warn("视频对象[{}]不属于调用方[{}]", objectId, callerService);
            throw new OssException(OssErrorCode.VIDEO_NOT_FOUND);
        }
        return videoObject;
    }

    private String requireCaller(String callerServiceName) {
        if (callerServiceName == null || callerServiceName.isBlank()) {
            throw new OssException(OssErrorCode.INVALID_TOKEN);
        }
        try {
            return VideoValidationPolicy.validateServiceName(callerServiceName);
        } catch (VideoValidationException exception) {
            throw new OssException(OssErrorCode.PARAMETER_INVALID, "invalid caller service name");
        }
    }

    private static String resolveOperator(String operator, String callerService) {
        return operator == null || operator.isBlank() ? callerService : operator;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static VideoStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return VideoStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new OssException(OssErrorCode.PARAMETER_INVALID, "unsupported video status");
        }
    }

    private static OssException mapValidationFailure(VideoValidationException exception) {
        return switch (exception.getFailure()) {
            case INVALID_SERVICE_NAME, INVALID_FILENAME -> new OssException(OssErrorCode.PARAMETER_INVALID,
                    exception.getMessage());
            case UNSUPPORTED_MIME -> new OssException(OssErrorCode.VIDEO_UNSUPPORTED_MIME, exception.getMessage());
            case MIME_EXTENSION_MISMATCH -> new OssException(OssErrorCode.VIDEO_MIME_EXTENSION_MISMATCH,
                    exception.getMessage());
            case INVALID_DECLARED_SIZE -> new OssException(OssErrorCode.VIDEO_INVALID_DECLARED_SIZE,
                    exception.getMessage());
            case COVER_INVALID -> new OssException(OssErrorCode.VIDEO_COVER_INVALID, exception.getMessage());
            case ACTUAL_SIZE_INVALID -> new OssException(OssErrorCode.VIDEO_ACTUAL_SIZE_INVALID,
                    exception.getMessage());
            case ACTUAL_MIME_INVALID -> new OssException(OssErrorCode.VIDEO_ACTUAL_MIME_INVALID,
                    exception.getMessage());
            case ACTUAL_COVER_INVALID -> new OssException(OssErrorCode.VIDEO_COVER_INVALID_ACTUAL,
                    exception.getMessage());
        };
    }

    /**
     * 规范化后的上传申请声明
     */
    private record UploadDeclaration(String serviceName, String originalFilename, VideoMimeType contentType,
                                     long size, ImageMimeType coverContentType) {
    }

}
