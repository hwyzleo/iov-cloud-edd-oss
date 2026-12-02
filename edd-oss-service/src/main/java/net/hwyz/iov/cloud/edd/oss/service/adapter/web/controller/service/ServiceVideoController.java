package net.hwyz.iov.cloud.edd.oss.service.adapter.web.controller.service;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.edd.oss.api.vo.request.GenerateVideoUploadRequest;
import net.hwyz.iov.cloud.edd.oss.api.vo.request.VideoCoverUploadRequest;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.VideoObjectResponse;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.VideoUploadResponse;
import net.hwyz.iov.cloud.edd.oss.service.adapter.web.assembler.VideoWebAssembler;
import net.hwyz.iov.cloud.edd.oss.service.adapter.web.security.VideoCallerIdentity;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd.CompleteVideoUploadCmd;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd.GenerateVideoUploadCmd;
import net.hwyz.iov.cloud.edd.oss.service.application.service.VideoAppService;
import net.hwyz.iov.cloud.framework.common.constant.CustomHeaders;
import net.hwyz.iov.cloud.framework.web.controller.BaseController;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Service Video API（EDD-OSS-DSN-CR-004 §8.1）。
 * <p>
 * 所有端点要求 {@code X-Caller-Service}；请求体不携带 serviceName。
 *
 * @author hwyz_leo
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/service/video/v1")
public class ServiceVideoController extends BaseController {

    private final VideoAppService videoAppService;

    /**
     * 申请视频对象上传授权（视频及可选封面）。
     *
     * @param request 上传申请
     * @param header  调用方服务名请求头
     * @return 上传参数
     */
    @PostMapping("/uploads")
    public VideoUploadResponse generateUpload(
            @RequestBody @Valid GenerateVideoUploadRequest request,
            @RequestHeader(name = CustomHeaders.CALLER_SERVICE_NAME, required = false) String header) {
        String callerService = VideoCallerIdentity.require(header);
        log.info("业务服务[{}]申请视频上传 文件名[{}] 声明大小[{}] 封面[{}]", callerService,
                request.getOriginalFilename(), request.getSize(), request.getCover() != null);
        return VideoWebAssembler.toResponse(videoAppService.generate(toCmd(request), callerService));
    }

    /**
     * 完成视频对象上传核验。
     *
     * @param objectId 对象标识
     * @param header   调用方服务名请求头
     * @return 已核验的视频对象
     */
    @PostMapping("/uploads/{objectId}/complete")
    public VideoObjectResponse completeUpload(@PathVariable("objectId") String objectId,
                                              @RequestHeader(name = CustomHeaders.CALLER_SERVICE_NAME,
                                                      required = false) String header) {
        String callerService = VideoCallerIdentity.require(header);
        log.info("业务服务[{}]确认视频上传 objectId[{}]", callerService, objectId);
        CompleteVideoUploadCmd cmd = CompleteVideoUploadCmd.builder()
                .objectId(objectId)
                .callerService(callerService)
                .build();
        return VideoWebAssembler.toServiceResponse(videoAppService.complete(cmd));
    }

    /**
     * API 请求转应用层命令。
     *
     * @param request 上传申请
     * @return 应用层命令
     */
    public static GenerateVideoUploadCmd toCmd(GenerateVideoUploadRequest request) {
        VideoCoverUploadRequest cover = request.getCover();
        return GenerateVideoUploadCmd.builder()
                .originalFilename(request.getOriginalFilename())
                .contentType(request.getContentType())
                .size(request.getSize())
                .coverOriginalFilename(cover == null ? null : cover.getOriginalFilename())
                .coverContentType(cover == null ? null : cover.getContentType())
                .coverSize(cover == null ? null : cover.getSize())
                .build();
    }

}
