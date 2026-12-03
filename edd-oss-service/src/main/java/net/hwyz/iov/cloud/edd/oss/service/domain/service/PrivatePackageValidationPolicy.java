package net.hwyz.iov.cloud.edd.oss.service.domain.service;

import net.hwyz.iov.cloud.edd.oss.service.domain.exception.PrivatePackageValidationException;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageBusinessType;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 私有资源包参数与格式策略（EDD-OSS-DSN-CR-005 §4.3）。
 * <p>
 * 只校验元数据，不读取 ZIP 正文；对象键只允许服务端生成，不含原始文件名或业务 ID。
 *
 * @author hwyz_leo
 */
public final class PrivatePackageValidationPolicy {

    /**
     * 默认对象键前缀
     */
    public static final String DEFAULT_OBJECT_KEY_PREFIX = "packages";
    /**
     * 调用方服务名格式
     */
    public static final Pattern SERVICE_NAME_PATTERN = Pattern.compile("[a-z0-9][a-z0-9-]{0,63}");
    /**
     * 对象键前缀格式
     */
    public static final Pattern OBJECT_KEY_PREFIX_PATTERN = Pattern.compile("[a-z0-9][a-z0-9-]{0,31}");
    /**
     * SHA-256 十六进制格式
     */
    public static final Pattern SHA256_PATTERN = Pattern.compile("[0-9a-f]{64}");
    /**
     * 对象标识 UUID 格式
     */
    public static final Pattern OBJECT_ID_PATTERN =
            Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    /**
     * requestId 最大长度
     */
    public static final int MAX_REQUEST_ID_LENGTH = 128;

    private static final DateTimeFormatter UTC_DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd")
            .withZone(ZoneOffset.UTC);

    private PrivatePackageValidationPolicy() {
    }

    /**
     * 校验并规范化调用方服务名。
     *
     * @param callerService 调用方服务名
     * @return 规范化后的服务名
     */
    public static String validateCallerService(String callerService) {
        if (callerService == null) {
            throw new PrivatePackageValidationException(PrivatePackageValidationException.Failure.INVALID_CALLER,
                    "caller service is missing");
        }
        String normalized = callerService.strip();
        if (!SERVICE_NAME_PATTERN.matcher(normalized).matches()) {
            throw new PrivatePackageValidationException(PrivatePackageValidationException.Failure.INVALID_CALLER,
                    "invalid caller service name");
        }
        return normalized;
    }

    /**
     * 校验业务类型：必须精确命中已知枚举且位于配置白名单内。
     *
     * @param businessType        业务类型值
     * @param allowedBusinessTypes 配置白名单
     * @return 业务类型
     */
    public static PrivatePackageBusinessType validateBusinessType(String businessType,
                                                                  Collection<String> allowedBusinessTypes) {
        PrivatePackageBusinessType parsed = PrivatePackageBusinessType.fromValue(businessType)
                .orElseThrow(() -> new PrivatePackageValidationException(
                        PrivatePackageValidationException.Failure.INVALID_BUSINESS_TYPE,
                        "unsupported business type"));
        if (allowedBusinessTypes == null || allowedBusinessTypes.isEmpty()
                || allowedBusinessTypes.stream().noneMatch(parsed.name()::equals)) {
            throw new PrivatePackageValidationException(
                    PrivatePackageValidationException.Failure.INVALID_BUSINESS_TYPE,
                    "business type is not allowed by configuration");
        }
        return parsed;
    }

    /**
     * 校验 requestId：去首尾空白后 1～128 字符且无控制字符。
     *
     * @param requestId 幂等键
     * @return 规范化后的幂等键
     */
    public static String validateRequestId(String requestId) {
        if (requestId == null) {
            throw new PrivatePackageValidationException(
                    PrivatePackageValidationException.Failure.INVALID_REQUEST_ID, "requestId is required");
        }
        String normalized = requestId.strip();
        if (normalized.isEmpty() || normalized.length() > MAX_REQUEST_ID_LENGTH) {
            throw new PrivatePackageValidationException(
                    PrivatePackageValidationException.Failure.INVALID_REQUEST_ID,
                    "requestId length must be between 1 and " + MAX_REQUEST_ID_LENGTH);
        }
        for (int index = 0; index < normalized.length(); index++) {
            char current = normalized.charAt(index);
            if (current < 0x20 || current == 0x7F) {
                throw new PrivatePackageValidationException(
                        PrivatePackageValidationException.Failure.INVALID_REQUEST_ID,
                        "requestId must not contain control characters");
            }
        }
        return normalized;
    }

    /**
     * 解析声明的 Content-Type：去空白、转小写并精确命中配置白名单。
     *
     * @param contentType         声明值
     * @param allowedContentTypes 配置白名单
     * @return 规范化后的 Content-Type
     */
    public static String validateContentType(String contentType, Collection<String> allowedContentTypes) {
        if (contentType == null || contentType.isBlank()) {
            throw new PrivatePackageValidationException(
                    PrivatePackageValidationException.Failure.UNSUPPORTED_CONTENT_TYPE,
                    "content type is required");
        }
        String normalized = contentType.trim().toLowerCase(Locale.ROOT);
        boolean allowed = allowedContentTypes != null && allowedContentTypes.stream()
                .filter(candidate -> candidate != null && !candidate.isBlank())
                .anyMatch(candidate -> candidate.trim().toLowerCase(Locale.ROOT).equals(normalized));
        if (!allowed) {
            throw new PrivatePackageValidationException(
                    PrivatePackageValidationException.Failure.UNSUPPORTED_CONTENT_TYPE,
                    "unsupported private package content type");
        }
        return normalized;
    }

    /**
     * 校验声明大小：大于 0 且不超过配置上限。
     *
     * @param sizeBytes    声明字节数
     * @param maxSizeBytes 配置上限
     * @return 声明字节数
     */
    public static long validateDeclaredSize(Long sizeBytes, long maxSizeBytes) {
        if (sizeBytes == null || sizeBytes <= 0 || sizeBytes > maxSizeBytes) {
            throw new PrivatePackageValidationException(PrivatePackageValidationException.Failure.INVALID_SIZE,
                    "declared private package size is out of range");
        }
        return sizeBytes;
    }

    /**
     * 校验 SHA-256：64 位小写十六进制。
     *
     * @param sha256Hex 摘要
     * @return 规范化后的摘要
     */
    public static String validateSha256(String sha256Hex) {
        if (sha256Hex == null) {
            throw new PrivatePackageValidationException(PrivatePackageValidationException.Failure.INVALID_SHA256,
                    "sha256 is required");
        }
        String normalized = sha256Hex.trim().toLowerCase(Locale.ROOT);
        if (!SHA256_PATTERN.matcher(normalized).matches()) {
            throw new PrivatePackageValidationException(PrivatePackageValidationException.Failure.INVALID_SHA256,
                    "sha256 must be 64 lowercase hexadecimal characters");
        }
        return normalized;
    }

    /**
     * 解析上传授权 TTL：缺省使用默认值，否则必须大于 0 且不超过配置上限。
     *
     * @param ttlSeconds        调用方请求 TTL
     * @param defaultTtlSeconds 默认 TTL
     * @param maxTtlSeconds     最大 TTL
     * @return 生效 TTL 秒数
     */
    public static int resolveTtlSeconds(Integer ttlSeconds, long defaultTtlSeconds, long maxTtlSeconds) {
        long effective = ttlSeconds == null ? defaultTtlSeconds : ttlSeconds;
        if (effective <= 0 || effective > maxTtlSeconds) {
            throw new PrivatePackageValidationException(PrivatePackageValidationException.Failure.INVALID_TTL,
                    "invalid ttlSeconds");
        }
        return (int) effective;
    }

    /**
     * 校验对象键前缀：非空、小写字母数字与连字符、长度 1～32。
     *
     * @param keyPrefix 对象键前缀
     * @return 规范化后的前缀
     */
    public static String validateKeyPrefix(String keyPrefix) {
        if (keyPrefix == null || keyPrefix.isBlank()) {
            throw new IllegalArgumentException("private package key prefix is required");
        }
        String normalized = keyPrefix.strip();
        if (!OBJECT_KEY_PREFIX_PATTERN.matcher(normalized).matches()) {
            throw new IllegalArgumentException("invalid private package key prefix");
        }
        return normalized;
    }

    /**
     * 生成对象键：{keyPrefix}/{callerService}/{businessType}/{yyyyMMdd}/{objectId}。
     *
     * @param keyPrefix     对象键前缀
     * @param callerService 调用方服务名
     * @param businessType  业务类型
     * @param authorizedAt  授权时间（UTC 日期）
     * @param objectId      对象标识
     * @return 对象键
     */
    public static String buildObjectKey(String keyPrefix, String callerService,
                                        PrivatePackageBusinessType businessType, Instant authorizedAt,
                                        String objectId) {
        String prefix = validateKeyPrefix(keyPrefix);
        validateCallerService(callerService);
        if (businessType == null || authorizedAt == null || objectId == null
                || !OBJECT_ID_PATTERN.matcher(objectId).matches()) {
            throw new IllegalArgumentException("businessType, authorizedAt and objectId are required to build key");
        }
        return prefix + "/" + callerService + "/" + businessType.name() + "/"
                + UTC_DATE_FORMATTER.format(authorizedAt) + "/" + objectId;
    }

}
