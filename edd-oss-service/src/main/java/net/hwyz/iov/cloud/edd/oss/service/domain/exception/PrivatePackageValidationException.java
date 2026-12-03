package net.hwyz.iov.cloud.edd.oss.service.domain.exception;

import lombok.Getter;

/**
 * 私有资源包参数校验异常（EDD-OSS-DSN-CR-005 §4.3）。
 * <p>
 * 应用层映射为 811037～811041 / 400，不泄露内部细节。
 *
 * @author hwyz_leo
 */
@Getter
public class PrivatePackageValidationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final Failure failure;

    public PrivatePackageValidationException(Failure failure, String message) {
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
        INVALID_CALLER,
        /**
         * businessType 不在白名单
         */
        INVALID_BUSINESS_TYPE,
        /**
         * requestId 非法
         */
        INVALID_REQUEST_ID,
        /**
         * Content-Type 不在白名单
         */
        UNSUPPORTED_CONTENT_TYPE,
        /**
         * 声明大小非法
         */
        INVALID_SIZE,
        /**
         * SHA-256 非法
         */
        INVALID_SHA256,
        /**
         * ttlSeconds 非法
         */
        INVALID_TTL
    }

}
