package net.hwyz.iov.cloud.edd.oss.service.common.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import net.hwyz.iov.cloud.framework.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * OSS 服务错误码（EDD-OSS-DSN-CR-001 §11）。
 * <p>
 * 错误码与 HTTP 状态必须成对保持稳定：客户端按 code 判定业务语义，按 HTTP 状态判定传输结果。
 *
 * @author hwyz_leo
 */
@Getter
@AllArgsConstructor
public enum OssErrorCode implements ErrorCode {

    /**
     * 通用参数错误
     */
    PARAMETER_INVALID("OSS-811001", "Invalid request parameter", HttpStatus.BAD_REQUEST),
    /**
     * 不支持的 MIME/扩展名
     */
    UNSUPPORTED_MIME("OSS-811002", "Unsupported image type or extension", HttpStatus.BAD_REQUEST),
    /**
     * 扩展名与声明 MIME 不匹配
     */
    MIME_EXTENSION_MISMATCH("OSS-811003", "File extension does not match declared content type", HttpStatus.BAD_REQUEST),
    /**
     * 声明大小非法
     */
    INVALID_DECLARED_SIZE("OSS-811004", "Declared image size is out of range", HttpStatus.BAD_REQUEST),
    /**
     * 素材名称或备注非法
     */
    ASSET_INVALID("OSS-811005", "Asset name or description is invalid", HttpStatus.BAD_REQUEST),
    /**
     * 调用方身份缺失或非法
     */
    INVALID_TOKEN("OSS-811006", "Caller identity is missing or invalid", HttpStatus.UNAUTHORIZED),
    /**
     * objectId 不存在，或任务不属于当前调用方
     */
    OBJECT_NOT_FOUND("OSS-811007", "Image object not found", HttpStatus.NOT_FOUND),
    /**
     * replacementId 不存在或不属于 objectId
     */
    REPLACEMENT_NOT_FOUND("OSS-811008", "Image replacement task not found", HttpStatus.NOT_FOUND),
    /**
     * PENDING 任务已过期
     */
    UPLOAD_EXPIRED("OSS-811009", "Image upload task has expired", HttpStatus.CONFLICT),
    /**
     * 当前状态不允许操作
     */
    INVALID_STATE("OSS-811010", "Operation is not allowed in current image state", HttpStatus.CONFLICT),
    /**
     * 非幂等并发状态冲突
     */
    CONCURRENT_CONFLICT("OSS-811011", "Concurrent image state conflict", HttpStatus.CONFLICT),
    /**
     * 活动替换、提升中操作或其他并发冲突
     */
    REPLACEMENT_CONFLICT("OSS-811012", "Image replacement conflict", HttpStatus.CONFLICT),
    /**
     * COS 对象尚不存在
     */
    IMAGE_NOT_UPLOADED("OSS-811013", "Image object has not been uploaded", HttpStatus.UNPROCESSABLE_ENTITY),
    /**
     * 实际大小为空、为 0 或超限
     */
    ACTUAL_SIZE_INVALID("OSS-811014", "Uploaded image size is invalid", HttpStatus.UNPROCESSABLE_ENTITY),
    /**
     * 实际 MIME 不支持或与申请不一致
     */
    ACTUAL_MIME_INVALID("OSS-811015", "Uploaded image content type is invalid", HttpStatus.UNPROCESSABLE_ENTITY),
    /**
     * COS HEAD、删除或签名操作失败
     */
    STORAGE_ERROR("OSS-811017", "Object storage operation failed", HttpStatus.BAD_GATEWAY),
    /**
     * LogObject 登记不存在（EDD-OSS-DSN-CR-003 §10.1）
     */
    LOG_OBJECT_NOT_FOUND("OSS-811018", "Log object registration not found", HttpStatus.NOT_FOUND),
    /**
     * complete 时 COS 物理日志对象不存在
     */
    LOG_OBJECT_MISSING("OSS-811019", "Log object is missing in object storage", HttpStatus.UNPROCESSABLE_ENTITY),
    /**
     * HEAD 实际大小与声明不一致
     */
    LOG_SIZE_MISMATCH("OSS-811020", "Uploaded log size does not match declared size",
            HttpStatus.UNPROCESSABLE_ENTITY),
    /**
     * 签名 SHA-256 元数据缺失或与声明不一致
     */
    LOG_DIGEST_MISMATCH("OSS-811021", "Uploaded log digest does not match declared digest",
            HttpStatus.UNPROCESSABLE_ENTITY),
    /**
     * 日志状态不允许操作、已过期或非 UPLOADED 下载
     */
    LOG_STATE_CONFLICT("OSS-811022", "Operation is not allowed in current log state", HttpStatus.CONFLICT),
    /**
     * 同 (callerService,businessType,requestId) 对应不同申请参数
     */
    LOG_IDEMPOTENCY_CONFLICT("OSS-811023", "Log upload request conflicts with an existing request",
            HttpStatus.CONFLICT),
    /**
     * 目标 LogObject 不属于当前调用方
     */
    LOG_NOT_OWNER("OSS-811024", "Log object does not belong to the caller", HttpStatus.FORBIDDEN),
    /**
     * HEAD 实际 Content-Type 与声明不一致
     */
    LOG_CONTENT_TYPE_MISMATCH("OSS-811025", "Uploaded log content type does not match declared content type",
            HttpStatus.UNPROCESSABLE_ENTITY),
    /**
     * 视频 MIME/扩展名不受支持（EDD-OSS-DSN-CR-004 §10）
     */
    VIDEO_UNSUPPORTED_MIME("OSS-811026", "Unsupported video type or extension", HttpStatus.BAD_REQUEST),
    /**
     * 视频扩展名与声明 MIME 不匹配
     */
    VIDEO_MIME_EXTENSION_MISMATCH("OSS-811027",
            "Video file extension does not match declared content type", HttpStatus.BAD_REQUEST),
    /**
     * 视频声明大小非法
     */
    VIDEO_INVALID_DECLARED_SIZE("OSS-811028", "Declared video size is out of range", HttpStatus.BAD_REQUEST),
    /**
     * 封面 MIME/扩展名/大小非法
     */
    VIDEO_COVER_INVALID("OSS-811029", "Video cover declaration is invalid", HttpStatus.BAD_REQUEST),
    /**
     * 视频对象不存在或不属于调用方
     */
    VIDEO_NOT_FOUND("OSS-811030", "Video object not found", HttpStatus.NOT_FOUND),
    /**
     * 视频 PENDING 已过期
     */
    VIDEO_UPLOAD_EXPIRED("OSS-811031", "Video upload task has expired", HttpStatus.CONFLICT),
    /**
     * 视频状态不允许操作
     */
    VIDEO_STATE_CONFLICT("OSS-811032", "Operation is not allowed in current video state", HttpStatus.CONFLICT),
    /**
     * 视频 COS 对象尚不存在
     */
    VIDEO_NOT_UPLOADED("OSS-811033", "Video object has not been uploaded", HttpStatus.UNPROCESSABLE_ENTITY),
    /**
     * 视频实际大小非法
     */
    VIDEO_ACTUAL_SIZE_INVALID("OSS-811034", "Uploaded video size is invalid", HttpStatus.UNPROCESSABLE_ENTITY),
    /**
     * 视频实际 MIME 不支持或不一致
     */
    VIDEO_ACTUAL_MIME_INVALID("OSS-811035", "Uploaded video content type is invalid",
            HttpStatus.UNPROCESSABLE_ENTITY),
    /**
     * 封面对象不存在或实际元数据非法
     */
    VIDEO_COVER_INVALID_ACTUAL("OSS-811036", "Uploaded video cover is missing or invalid",
            HttpStatus.UNPROCESSABLE_ENTITY),
    /**
     * 私有包 businessType 不在白名单（EDD-OSS-DSN-CR-005 §10）
     */
    PRIVATE_PACKAGE_BUSINESS_TYPE_INVALID("OSS-811037", "Unsupported private package business type",
            HttpStatus.BAD_REQUEST),
    /**
     * 私有包声明大小非法
     */
    PRIVATE_PACKAGE_INVALID_DECLARED_SIZE("OSS-811038", "Declared private package size is out of range",
            HttpStatus.BAD_REQUEST),
    /**
     * 私有包 sha256Hex 格式非法
     */
    PRIVATE_PACKAGE_INVALID_SHA256("OSS-811039", "Private package sha256 must be 64 lowercase hexadecimal "
            + "characters", HttpStatus.BAD_REQUEST),
    /**
     * 私有包 contentType 不在白名单
     */
    PRIVATE_PACKAGE_UNSUPPORTED_CONTENT_TYPE("OSS-811040", "Unsupported private package content type",
            HttpStatus.BAD_REQUEST),
    /**
     * 私有包 ttlSeconds 非法
     */
    PRIVATE_PACKAGE_INVALID_TTL("OSS-811041", "Invalid private package upload ttlSeconds",
            HttpStatus.BAD_REQUEST),
    /**
     * 私有包登记不存在
     */
    PRIVATE_PACKAGE_NOT_FOUND("OSS-811042", "Private package registration not found", HttpStatus.NOT_FOUND),
    /**
     * 目标私有包不属于当前调用方
     */
    PRIVATE_PACKAGE_NOT_OWNER("OSS-811043", "Private package does not belong to the caller",
            HttpStatus.FORBIDDEN),
    /**
     * 同 (callerService,businessType,requestId) 对应不同申请参数
     */
    PRIVATE_PACKAGE_IDEMPOTENCY_CONFLICT("OSS-811044",
            "Private package upload request conflicts with an existing request", HttpStatus.CONFLICT),
    /**
     * 私有包状态不允许操作、已过期或非 UPLOADED 下载
     */
    PRIVATE_PACKAGE_STATE_CONFLICT("OSS-811045", "Operation is not allowed in current private package state",
            HttpStatus.CONFLICT),
    /**
     * complete 时 COS 物理私有包对象不存在
     */
    PRIVATE_PACKAGE_OBJECT_MISSING("OSS-811046", "Private package object is missing in object storage",
            HttpStatus.UNPROCESSABLE_ENTITY),
    /**
     * HEAD 实际大小与声明不一致
     */
    PRIVATE_PACKAGE_SIZE_MISMATCH("OSS-811047",
            "Uploaded private package size does not match declared size", HttpStatus.UNPROCESSABLE_ENTITY),
    /**
     * HEAD 实际 Content-Type 与声明不一致
     */
    PRIVATE_PACKAGE_CONTENT_TYPE_MISMATCH("OSS-811048",
            "Uploaded private package content type does not match declared content type",
            HttpStatus.UNPROCESSABLE_ENTITY),
    /**
     * 签名 SHA-256 元数据缺失或与声明不一致
     */
    PRIVATE_PACKAGE_DIGEST_MISMATCH("OSS-811049",
            "Uploaded private package digest does not match declared digest", HttpStatus.UNPROCESSABLE_ENTITY),
    /**
     * 未分类内部错误
     */
    INTERNAL_ERROR("OSS-811016", "Internal server error", HttpStatus.INTERNAL_SERVER_ERROR);

    private final String code;
    private final String message;
    private final HttpStatus httpStatus;

}
