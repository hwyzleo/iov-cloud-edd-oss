package net.hwyz.iov.cloud.edd.oss.service.adapter.web.assembler;

import net.hwyz.iov.cloud.edd.oss.api.vo.response.VideoCoverUploadResponse;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.VideoObjectResponse;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.VideoUploadResponse;
import net.hwyz.iov.cloud.edd.oss.service.adapter.web.vo.response.VideoPreviewResponse;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.VideoObjectResult;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.VideoUploadResult;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoStatus;

import java.time.Instant;

/**
 * 视频对象 Web 层转换器（EDD-OSS-DSN-CR-004 §8）。
 * <p>
 * 时间契约：对外统一 epoch milliseconds；未发生的时间返回 null。
 *
 * @author hwyz_leo
 */
public final class VideoWebAssembler {

    private VideoWebAssembler() {
    }

    /**
     * 上传授权结果转 API 响应。
     *
     * @param result 应用层结果
     * @return API 响应
     */
    public static VideoUploadResponse toResponse(VideoUploadResult result) {
        VideoCoverUploadResponse cover = result.getCoverObjectKey() == null ? null
                : VideoCoverUploadResponse.builder()
                .objectKey(result.getCoverObjectKey())
                .uploadUrl(result.getCoverUploadUrl())
                .build();
        return VideoUploadResponse.builder()
                .objectId(result.getObjectId())
                .objectKey(result.getObjectKey())
                .uploadUrl(result.getUploadUrl())
                .cover(cover)
                .uploadMode(result.getUploadMode())
                .expiresAt(toEpochMilli(result.getExpiresAt()))
                .maxSizeBytes(result.getMaxSizeBytes())
                .build();
    }

    /**
     * 视频对象结果转完整响应（MPT 管理接口）。
     *
     * @param result 应用层结果
     * @return API 响应
     */
    public static VideoObjectResponse toResponse(VideoObjectResult result) {
        return VideoObjectResponse.builder()
                .objectId(result.getObjectId())
                .serviceName(result.getServiceName())
                .originalFilename(result.getOriginalFilename())
                .objectKey(result.getObjectKey())
                .provider(result.getProvider())
                .region(result.getRegion())
                .bucketName(result.getBucketName())
                .permission(result.getPermission())
                .declaredContentType(result.getDeclaredContentType() == null ? null
                        : result.getDeclaredContentType().getValue())
                .declaredSize(result.getDeclaredSize())
                .actualContentType(result.getActualContentType() == null ? null
                        : result.getActualContentType().getValue())
                .actualSize(result.getActualSize())
                .etag(result.getEtag())
                .accessUrl(result.getAccessUrl())
                .coverObjectKey(result.getCoverObjectKey())
                .coverContentType(result.getCoverContentType() == null ? null
                        : result.getCoverContentType().getValue())
                .coverSize(result.getCoverSize())
                .coverEtag(result.getCoverEtag())
                .coverAccessUrl(result.getCoverAccessUrl())
                .status(result.getStatus() == null ? null : result.getStatus().name())
                .expireTime(toEpochMilli(result.getExpireTime()))
                .uploadTime(toEpochMilli(result.getUploadTime()))
                .deleteTime(toEpochMilli(result.getDeleteTime()))
                .deleteBy(result.getDeleteBy())
                .createBy(result.getCreateBy())
                .createTime(toEpochMilli(result.getCreateTime()))
                .modifyBy(result.getModifyBy())
                .modifyTime(toEpochMilli(result.getModifyTime()))
                .build();
    }

    /**
     * 视频对象结果转 Service API 响应（§11）：不暴露后台审计字段与封面维护字段。
     *
     * @param result 应用层结果
     * @return API 响应
     */
    public static VideoObjectResponse toServiceResponse(VideoObjectResult result) {
        VideoObjectResponse response = toResponse(result);
        response.setDeleteTime(null);
        response.setDeleteBy(null);
        response.setCreateBy(null);
        response.setCreateTime(null);
        response.setModifyBy(null);
        response.setModifyTime(null);
        response.setCoverObjectKey(null);
        response.setCoverContentType(null);
        response.setCoverSize(null);
        response.setCoverEtag(null);
        return response;
    }

    /**
     * 视频对象结果转播放预览响应；只有 UPLOADED 可播放。
     *
     * @param result 应用层结果
     * @return 播放预览响应
     */
    public static VideoPreviewResponse toPreviewResponse(VideoObjectResult result) {
        boolean playable = result.getStatus() == VideoStatus.UPLOADED && result.getAccessUrl() != null;
        return VideoPreviewResponse.builder()
                .objectId(result.getObjectId())
                .status(result.getStatus() == null ? null : result.getStatus().name())
                .playable(playable)
                .playUrl(playable ? result.getAccessUrl() : null)
                .coverUrl(playable ? result.getCoverAccessUrl() : null)
                .build();
    }

    private static Long toEpochMilli(Instant instant) {
        return instant == null ? null : instant.toEpochMilli();
    }

}
