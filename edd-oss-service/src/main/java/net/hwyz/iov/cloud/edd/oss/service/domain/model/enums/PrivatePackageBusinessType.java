package net.hwyz.iov.cloud.edd.oss.service.domain.model.enums;

import java.util.Arrays;
import java.util.Optional;

/**
 * 私有资源包业务类型（EDD-OSS-DSN-CR-005 §4.3）。
 * <p>
 * 本期仅开放 {@link #MDM_VEHICLE_BODY_PACKAGE}；新增类型必须通过新 CR 明确。
 *
 * @author hwyz_leo
 */
public enum PrivatePackageBusinessType {

    /**
     * MDM 车型车身资源包
     */
    MDM_VEHICLE_BODY_PACKAGE;

    /**
     * 解析业务类型，精确匹配且区分大小写。
     *
     * @param value 业务类型值
     * @return 业务类型
     */
    public static Optional<PrivatePackageBusinessType> fromValue(String value) {
        if (value == null) {
            return Optional.empty();
        }
        String normalized = value.trim();
        return Arrays.stream(values())
                .filter(type -> type.name().equals(normalized))
                .findFirst();
    }

}
