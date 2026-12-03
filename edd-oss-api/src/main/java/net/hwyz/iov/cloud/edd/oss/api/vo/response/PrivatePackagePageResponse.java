package net.hwyz.iov.cloud.edd.oss.api.vo.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 私有资源包分页响应（EDD-OSS-DSN-CR-005 §8.1.5）。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PrivatePackagePageResponse {

    private long total;
    private int pageNum;
    private int pageSize;
    private List<PrivatePackageObjectResponse> items;

}
