package net.hwyz.iov.cloud.edd.oss.service.adapter.web.controller.mpt;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.edd.oss.api.vo.request.GenerateVideoUploadRequest;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.VideoObjectResponse;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.VideoUploadResponse;
import net.hwyz.iov.cloud.edd.oss.service.adapter.web.assembler.VideoWebAssembler;
import net.hwyz.iov.cloud.edd.oss.service.adapter.web.controller.service.ServiceVideoController;
import net.hwyz.iov.cloud.edd.oss.service.adapter.web.vo.request.VideoObjectQueryRequest;
import net.hwyz.iov.cloud.edd.oss.service.adapter.web.vo.response.VideoPreviewResponse;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd.CompleteVideoUploadCmd;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.query.VideoObjectQuery;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.VideoObjectResult;
import net.hwyz.iov.cloud.edd.oss.service.application.service.VideoAppService;
import net.hwyz.iov.cloud.framework.audit.annotation.Log;
import net.hwyz.iov.cloud.framework.audit.enums.BusinessType;
import net.hwyz.iov.cloud.framework.common.bean.ApiResponse;
import net.hwyz.iov.cloud.framework.common.bean.PageResult;
import net.hwyz.iov.cloud.framework.security.annotation.RequiresPermissions;
import net.hwyz.iov.cloud.framework.security.util.SecurityUtils;
import net.hwyz.iov.cloud.framework.web.context.SecurityContextHolder;
import net.hwyz.iov.cloud.framework.web.controller.BaseController;
import net.hwyz.iov.cloud.framework.web.util.PageUtil;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * MPT 视频对象管理接口（EDD-OSS-DSN-CR-004 §8.2）。
 * <p>
 * 管理页上传固定归属 {@code edd-oss}，操作人取自 SecurityUtils；列表使用数据库物理分页。
 *
 * @author hwyz_leo
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/mpt/video/v1/objects")
public class MptVideoController extends BaseController {

    /**
     * MPT 管理通道固定归属服务名
     */
    public static final String MPT_SERVICE_NAME = "edd-oss";

    private final VideoAppService videoAppService;

    /**
     * 数据库分页查询视频对象。
     *
     * @param request 查询条件
     * @return 分页结果
     */
    @RequiresPermissions("oss:video:list")
    @GetMapping("/list")
    public ApiResponse<PageResult<VideoObjectResponse>> list(VideoObjectQueryRequest request) {
        log.info("管理后台用户[{}]分页查询视频对象", SecurityContextHolder.getUserName());
        startPage();
        VideoObjectQuery query = VideoObjectQuery.builder()
                .serviceName(request.getServiceName())
                .status(request.getStatus())
                .contentType(request.getContentType())
                .objectKey(request.getObjectKey())
                .originalFilename(request.getOriginalFilename())
                .uploadBeginTime(toInstant(request.getUploadBeginTime()))
                .uploadEndTime(toInstant(request.getUploadEndTime()))
                .build();
        List<VideoObjectResult> results = videoAppService.search(query);
        return ApiResponse.ok(getPageResult(PageUtil.convert(results, VideoWebAssembler::toResponse)));
    }

    /**
     * 查询视频对象完整详情。
     *
     * @param objectId 对象标识
     * @return 视频对象
     */
    @RequiresPermissions("oss:video:query")
    @GetMapping("/{objectId}")
    public ApiResponse<VideoObjectResponse> detail(@PathVariable("objectId") String objectId) {
        log.info("管理后台用户[{}]查询视频对象[{}]", SecurityContextHolder.getUserName(), objectId);
        return ApiResponse.ok(VideoWebAssembler.toResponse(videoAppService.detail(objectId)));
    }

    /**
     * 获取视频播放预览信息。
     *
     * @param objectId 对象标识
     * @return 播放预览信息
     */
    @RequiresPermissions("oss:video:preview")
    @GetMapping("/{objectId}/preview")
    public ApiResponse<VideoPreviewResponse> preview(@PathVariable("objectId") String objectId) {
        log.info("管理后台用户[{}]预览视频对象[{}]", SecurityContextHolder.getUserName(), objectId);
        return ApiResponse.ok(VideoWebAssembler.toPreviewResponse(videoAppService.detail(objectId)));
    }

    /**
     * 删除视频对象（UPLOADED 先删 COS 对象；PENDING 清理未完成记录）。
     *
     * @param objectId 对象标识
     * @return 结果
     */
    @Log(title = "视频对象管理", businessType = BusinessType.DELETE)
    @RequiresPermissions("oss:video:remove")
    @DeleteMapping("/{objectId}")
    public ApiResponse<Void> remove(@PathVariable("objectId") String objectId) {
        String operator = currentOperator();
        log.info("管理后台用户[{}]删除视频对象[{}]", SecurityContextHolder.getUserName(), objectId);
        videoAppService.delete(objectId, operator);
        return ApiResponse.ok();
    }

    /**
     * 申请视频上传（固定归属 edd-oss）。
     *
     * @param request 上传申请
     * @return 上传参数
     */
    @Log(title = "视频对象管理", businessType = BusinessType.INSERT)
    @RequiresPermissions("oss:video:upload")
    @PostMapping("/uploads")
    public ApiResponse<VideoUploadResponse> generateUpload(
            @RequestBody @Valid GenerateVideoUploadRequest request) {
        log.info("管理后台用户[{}]申请视频上传 文件名[{}] 声明大小[{}]", SecurityContextHolder.getUserName(),
                request.getOriginalFilename(), request.getSize());
        return ApiResponse.ok(VideoWebAssembler.toResponse(
                videoAppService.generate(ServiceVideoController.toCmd(request), MPT_SERVICE_NAME)));
    }

    /**
     * 完成视频上传核验（固定归属 edd-oss）。
     *
     * @param objectId 对象标识
     * @return 视频对象
     */
    @Log(title = "视频对象管理", businessType = BusinessType.UPDATE)
    @RequiresPermissions("oss:video:upload")
    @PostMapping("/uploads/{objectId}/complete")
    public ApiResponse<VideoObjectResponse> completeUpload(@PathVariable("objectId") String objectId) {
        String operator = currentOperator();
        log.info("管理后台用户[{}]确认视频上传 objectId[{}]", SecurityContextHolder.getUserName(), objectId);
        CompleteVideoUploadCmd cmd = CompleteVideoUploadCmd.builder()
                .objectId(objectId)
                .callerService(MPT_SERVICE_NAME)
                .operator(operator)
                .build();
        return ApiResponse.ok(VideoWebAssembler.toResponse(videoAppService.complete(cmd)));
    }

    private String currentOperator() {
        Long operatorId = SecurityUtils.getUserId();
        return operatorId == null ? "unknown" : operatorId.toString();
    }

    private Instant toInstant(Long epochMilli) {
        return epochMilli == null ? null : Instant.ofEpochMilli(epochMilli);
    }

}
