package net.hwyz.iov.cloud.edd.oss.api.fallback;

import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.edd.oss.api.service.PrivatePackageService;
import net.hwyz.iov.cloud.edd.oss.api.vo.request.GeneratePrivatePackageUploadRequest;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.PrivatePackageDownloadUrlResponse;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.PrivatePackageObjectResponse;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.PrivatePackagePageResponse;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.PrivatePackageUploadResponse;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/**
 * 私有资源包服务降级工厂（EDD-OSS-DSN-CR-005 §8.1）。
 * <p>
 * 必须 fail-closed：不得返回伪造的 objectId、上传/下载地址、UPLOADED 或成功结果。
 *
 * @author hwyz_leo
 */
@Slf4j
@Component
public class PrivatePackageServiceFallbackFactory implements FallbackFactory<PrivatePackageService> {

    @Override
    public PrivatePackageService create(Throwable cause) {
        log.error("[OSS] 私有资源包服务调用失败，进入降级", cause);
        return new PrivatePackageService() {
            @Override
            public PrivatePackageUploadResponse generateUpload(GeneratePrivatePackageUploadRequest request) {
                throw new IllegalStateException("私有资源包服务不可用，无法申请上传授权", cause);
            }

            @Override
            public PrivatePackageObjectResponse getObject(String objectId) {
                throw new IllegalStateException("私有资源包服务不可用，无法查询对象[" + objectId + "]", cause);
            }

            @Override
            public PrivatePackageObjectResponse completeUpload(String objectId) {
                throw new IllegalStateException("私有资源包服务不可用，无法完成上传核验[" + objectId + "]", cause);
            }

            @Override
            public PrivatePackageDownloadUrlResponse generateDownloadUrl(String objectId) {
                throw new IllegalStateException("私有资源包服务不可用，无法签发下载地址[" + objectId + "]", cause);
            }

            @Override
            public PrivatePackagePageResponse listObjects(String businessType, String status, Long beginTime,
                                                          Long endTime, Integer pageNum, Integer pageSize) {
                throw new IllegalStateException("私有资源包服务不可用，无法分页查询", cause);
            }
        };
    }

}
