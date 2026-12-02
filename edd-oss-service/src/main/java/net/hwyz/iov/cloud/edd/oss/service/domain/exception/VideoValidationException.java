package net.hwyz.iov.cloud.edd.oss.service.domain.exception;

import lombok.Getter;

/**
 * 视频参数校验异常（EDD-OSS-DSN-CR-004 §4.3、§10）。
 * <p>
 * 应用层按 {@link Failure} 映射为 811026～811029 / 811034～811036，不泄露内部细节。
 *
 * @author hwyz_leo
 */
@Getter
public class VideoValidationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final Failure failure;

    public VideoValidationException(Failure failure, String message) {
        super(message);
        this.failure = failure;
    }

    /**
     * 校验失败类型
     */
    public enum Failure {
        /**
         * 调用方服务名非法
         */
        INVALID_SERVICE_NAME,
        /**
         * 原始文件名非法
         */
        INVALID_FILENAME,
        /**
         * 视频 MIME/扩展名不受支持
         */
        UNSUPPORTED_MIME,
        /**
         * 视频扩展名与声明 MIME 不匹配
         */
        MIME_EXTENSION_MISMATCH,
        /**
         * 视频声明大小非法
         */
        INVALID_DECLARED_SIZE,
        /**
         * 封面 MIME/扩展名/大小非法
         */
        COVER_INVALID,
        /**
         * HEAD 实际大小非法
         */
        ACTUAL_SIZE_INVALID,
        /**
         * HEAD 实际 MIME 不受支持或与声明不一致
         */
        ACTUAL_MIME_INVALID,
        /**
         * 封面对象不存在或实际元数据非法
         */
        ACTUAL_COVER_INVALID
    }

}
