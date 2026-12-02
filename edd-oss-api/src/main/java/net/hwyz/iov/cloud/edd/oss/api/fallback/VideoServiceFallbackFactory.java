package net.hwyz.iov.cloud.edd.oss.api.fallback;

import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.edd.oss.api.service.VideoService;
import net.hwyz.iov.cloud.edd.oss.api.vo.request.GenerateVideoUploadRequest;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.VideoObjectResponse;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.VideoUploadResponse;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/**
 * 视频对象服务降级工厂（EDD-OSS-DSN-CR-004 §11）。
 * <p>
 * 必须 fail-closed：不得返回伪造的 objectId、上传地址、公开地址或 UPLOADED 成功状态。
 *
 * @author hwyz_leo
 */
@Slf4j
@Component
public class VideoServiceFallbackFactory implements FallbackFactory<VideoService> {

    @Override
    public VideoService create(Throwable cause) {
        log.error("[OSS] 视频对象服务调用失败，进入降级", cause);
        return new VideoService() {
            @Override
            public VideoUploadResponse generateUpload(GenerateVideoUploadRequest request) {
                throw new IllegalStateException("视频对象服务不可用，无法申请上传授权", cause);
            }

            @Override
            public VideoObjectResponse completeUpload(String objectId) {
                throw new IllegalStateException("视频对象服务不可用，无法完成上传核验[" + objectId + "]", cause);
            }
        };
    }

}
