package net.hwyz.iov.cloud.edd.oss.service.adapter.web.assembler;

import net.hwyz.iov.cloud.edd.oss.api.vo.response.PrivatePackageDownloadUrlResponse;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.PrivatePackageObjectResponse;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.PrivatePackageUploadResponse;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.PrivatePackageDownloadUrlResult;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.PrivatePackageResult;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.PrivatePackageUploadResult;

import java.time.Instant;

/**
 * 私有资源包 Web 层转换器（EDD-OSS-DSN-CR-005 §8）。
 * <p>
 * 时间契约：对外统一 epoch milliseconds；未发生的时间返回 null。
 * Service 通道不返回 deleteTime/deleteBy 管理审计字段。
 *
 * @author hwyz_leo
 */
public final class PrivatePackageWebAssembler {

    private PrivatePackageWebAssembler() {
    }

    /**
     * 上传授权结果转 API 响应。
     *
     * @param result 应用层结果
     * @return API 响应
     */
    public static PrivatePackageUploadResponse toUploadResponse(PrivatePackageUploadResult result) {
        return PrivatePackageUploadResponse.builder()
                .objectId(result.getObjectId())
                .objectKey(result.getObjectKey())
                .uploadUrl(result.getUploadUrl())
                .httpMethod(result.getHttpMethod())
                .headers(result.getHeaders())
                .expiresAt(toEpochMilli(result.getExpiresAt()))
                .maxSizeBytes(result.getMaxSizeBytes())
                .build();
    }

    /**
     * Service 通道登记事实转 API 响应（不含管理审计字段）。
     *
     * @param result 应用层结果
     * @return API 响应
     */
    public static PrivatePackageObjectResponse toServiceResponse(PrivatePackageResult result) {
        PrivatePackageObjectResponse response = toObjectResponse(result);
        response.setDeleteTime(null);
        response.setDeleteBy(null);
        return response;
    }

    /**
     * MPT 通道登记事实转 API 响应（含管理审计字段）。
     *
     * @param result 应用层结果
     * @return API 响应
     */
    public static PrivatePackageObjectResponse toManagementResponse(PrivatePackageResult result) {
        return toObjectResponse(result);
    }

    /**
     * 下载地址结果转 API 响应。
     *
     * @param result 应用层结果
     * @return API 响应
     */
    public static PrivatePackageDownloadUrlResponse toResponse(PrivatePackageDownloadUrlResult result) {
        return PrivatePackageDownloadUrlResponse.builder()
                .objectId(result.getObjectId())
                .downloadUrl(result.getDownloadUrl())
                .expiresAt(toEpochMilli(result.getExpiresAt()))
                .build();
    }

    private static PrivatePackageObjectResponse toObjectResponse(PrivatePackageResult result) {
        return PrivatePackageObjectResponse.builder()
                .objectId(result.getObjectId())
                .businessType(result.getBusinessType())
                .callerService(result.getCallerService())
                .requestId(result.getRequestId())
                .objectKey(result.getObjectKey())
                .contentType(result.getContentType())
                .sizeBytes(result.getSizeBytes())
                .actualSizeBytes(result.getActualSizeBytes())
                .sha256Hex(result.getSha256Hex())
                .actualSha256Hex(result.getActualSha256Hex())
                .etag(result.getEtag())
                .status(result.getStatus())
                .failureReason(result.getFailureReason())
                .authorizedAt(toEpochMilli(result.getAuthorizedAt()))
                .uploadedAt(toEpochMilli(result.getUploadedAt()))
                .expiresAt(toEpochMilli(result.getExpiresAt()))
                .receivedAt(toEpochMilli(result.getReceivedAt()))
                .deleteTime(toEpochMilli(result.getDeleteTime()))
                .deleteBy(result.getDeleteBy())
                .build();
    }

    private static Long toEpochMilli(Instant instant) {
        return instant == null ? null : instant.toEpochMilli();
    }

}
