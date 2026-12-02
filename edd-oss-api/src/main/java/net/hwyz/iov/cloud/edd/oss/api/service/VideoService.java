package net.hwyz.iov.cloud.edd.oss.api.service;

import net.hwyz.iov.cloud.edd.oss.api.fallback.VideoServiceFallbackFactory;
import net.hwyz.iov.cloud.edd.oss.api.vo.request.GenerateVideoUploadRequest;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.VideoObjectResponse;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.VideoUploadResponse;
import net.hwyz.iov.cloud.framework.common.constant.ServiceNameConstants;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * 通用视频对象服务接口（EDD-OSS-DSN-CR-004 §8.1）。
 * <p>
 * 仅允许内网业务服务通过 {@code X-Caller-Service} 调用；业务服务不得持有 COS Secret、
 * 引入 COS SDK 或直连视频存储。
 *
 * @author hwyz_leo
 */
@FeignClient(contextId = "videoService", value = ServiceNameConstants.EDD_OSS,
        path = "/api/service/video/v1", fallbackFactory = VideoServiceFallbackFactory.class)
public interface VideoService {

    /**
     * 申请视频对象上传授权（视频及可选封面）。
     *
     * @param request 上传申请
     * @return 上传参数
     */
    @PostMapping("/uploads")
    VideoUploadResponse generateUpload(@RequestBody GenerateVideoUploadRequest request);

    /**
     * 完成视频对象上传核验。
     *
     * @param objectId 对象标识
     * @return 已核验的视频对象
     */
    @PostMapping("/uploads/{objectId}/complete")
    VideoObjectResponse completeUpload(@PathVariable("objectId") String objectId);

}
