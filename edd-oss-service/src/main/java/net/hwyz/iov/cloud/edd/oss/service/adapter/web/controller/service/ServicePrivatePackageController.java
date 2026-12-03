package net.hwyz.iov.cloud.edd.oss.service.adapter.web.controller.service;

import com.github.pagehelper.Page;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.edd.oss.api.vo.request.GeneratePrivatePackageUploadRequest;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.PrivatePackageDownloadUrlResponse;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.PrivatePackageObjectResponse;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.PrivatePackagePageResponse;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.PrivatePackageUploadResponse;
import net.hwyz.iov.cloud.edd.oss.service.adapter.web.assembler.PrivatePackageWebAssembler;
import net.hwyz.iov.cloud.edd.oss.service.adapter.web.security.PrivatePackageCallerIdentity;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd.CompletePrivatePackageUploadCmd;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd.GeneratePrivatePackageUploadCmd;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.query.PrivatePackageQuery;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.PrivatePackageResult;
import net.hwyz.iov.cloud.edd.oss.service.application.service.PrivatePackageAppService;
import net.hwyz.iov.cloud.edd.oss.service.common.exception.OssErrorCode;
import net.hwyz.iov.cloud.edd.oss.service.common.exception.OssException;
import net.hwyz.iov.cloud.framework.common.bean.PageResult;
import net.hwyz.iov.cloud.framework.common.constant.CustomHeaders;
import net.hwyz.iov.cloud.framework.web.controller.BaseController;
import net.hwyz.iov.cloud.framework.web.util.PageUtil;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * Service PrivatePackage API（EDD-OSS-DSN-CR-005 §8.1）。
 * <p>
 * 所有端点要求 {@code X-Caller-Service}；分页使用数据库物理分页并强制调用方隔离。
 *
 * @author hwyz_leo
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/service/private-package/v1")
public class ServicePrivatePackageController extends BaseController {

    private static final int DEFAULT_PAGE_NUM = 1;
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 100;

    private final PrivatePackageAppService privatePackageAppService;

    /**
     * 申请私有资源包上传授权。
     *
     * @param request 上传申请
     * @param header  调用方服务名请求头
     * @return 上传参数
     */
    @PostMapping("/uploads")
    public PrivatePackageUploadResponse generateUpload(
            @RequestBody @Valid GeneratePrivatePackageUploadRequest request,
            @RequestHeader(name = CustomHeaders.CALLER_SERVICE_NAME, required = false) String header) {
        String callerService = PrivatePackageCallerIdentity.require(header);
        log.info("业务服务[{}]申请私有资源包上传 businessType[{}] requestId[{}] 声明大小[{}]", callerService,
                request.getBusinessType(), request.getRequestId(), request.getSizeBytes());
        GeneratePrivatePackageUploadCmd cmd = GeneratePrivatePackageUploadCmd.builder()
                .businessType(request.getBusinessType())
                .requestId(request.getRequestId())
                .contentType(request.getContentType())
                .sizeBytes(request.getSizeBytes())
                .sha256Hex(request.getSha256Hex())
                .ttlSeconds(request.getTtlSeconds())
                .build();
        return PrivatePackageWebAssembler.toUploadResponse(privatePackageAppService.generate(cmd, callerService));
    }

    /**
     * 查询私有资源包登记事实。
     *
     * @param objectId 对象标识
     * @param header   调用方服务名请求头
     * @return 登记事实
     */
    @GetMapping("/objects/{objectId}")
    public PrivatePackageObjectResponse getObject(
            @PathVariable("objectId") String objectId,
            @RequestHeader(name = CustomHeaders.CALLER_SERVICE_NAME, required = false) String header) {
        String callerService = PrivatePackageCallerIdentity.require(header);
        log.info("业务服务[{}]查询私有资源包[{}]", callerService, objectId);
        return PrivatePackageWebAssembler.toServiceResponse(
                privatePackageAppService.detail(objectId, callerService));
    }

    /**
     * 完成私有资源包上传核验。
     *
     * @param objectId 对象标识
     * @param header   调用方服务名请求头
     * @return 已核验的登记事实
     */
    @PostMapping("/objects/{objectId}/complete")
    public PrivatePackageObjectResponse completeUpload(
            @PathVariable("objectId") String objectId,
            @RequestHeader(name = CustomHeaders.CALLER_SERVICE_NAME, required = false) String header) {
        String callerService = PrivatePackageCallerIdentity.require(header);
        log.info("业务服务[{}]确认私有资源包上传 objectId[{}]", callerService, objectId);
        CompletePrivatePackageUploadCmd cmd = CompletePrivatePackageUploadCmd.builder()
                .objectId(objectId)
                .callerService(callerService)
                .build();
        return PrivatePackageWebAssembler.toServiceResponse(privatePackageAppService.complete(cmd));
    }

    /**
     * 申请短期下载地址。
     *
     * @param objectId 对象标识
     * @param header   调用方服务名请求头
     * @return 短期下载地址
     */
    @PostMapping("/objects/{objectId}/download-url")
    public PrivatePackageDownloadUrlResponse generateDownloadUrl(
            @PathVariable("objectId") String objectId,
            @RequestHeader(name = CustomHeaders.CALLER_SERVICE_NAME, required = false) String header) {
        String callerService = PrivatePackageCallerIdentity.require(header);
        log.info("业务服务[{}]申请私有资源包下载地址 objectId[{}]", callerService, objectId);
        return PrivatePackageWebAssembler.toResponse(
                privatePackageAppService.downloadUrl(objectId, callerService));
    }

    /**
     * 调用方隔离的数据库分页查询。
     *
     * @param businessType 业务类型
     * @param status       状态
     * @param beginTime    授权时间下界（含），epoch milliseconds
     * @param endTime      授权时间上界（不含），epoch milliseconds
     * @param pageNum      页码
     * @param pageSize     每页条数
     * @param header       调用方服务名请求头
     * @return 分页结果
     */
    @GetMapping("/objects")
    public PrivatePackagePageResponse listObjects(
            @RequestParam(value = "businessType", required = false) String businessType,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "beginTime", required = false) Long beginTime,
            @RequestParam(value = "endTime", required = false) Long endTime,
            @RequestParam(value = "pageNum", required = false) Integer pageNum,
            @RequestParam(value = "pageSize", required = false) Integer pageSize,
            @RequestHeader(name = CustomHeaders.CALLER_SERVICE_NAME, required = false) String header) {
        String callerService = PrivatePackageCallerIdentity.require(header);
        int effectivePageNum = pageNum == null ? DEFAULT_PAGE_NUM : pageNum;
        int effectivePageSize = pageSize == null ? DEFAULT_PAGE_SIZE : pageSize;
        if (effectivePageNum <= 0 || effectivePageSize <= 0 || effectivePageSize > MAX_PAGE_SIZE) {
            throw new OssException(OssErrorCode.PARAMETER_INVALID, "invalid pageNum or pageSize");
        }
        log.info("业务服务[{}]分页查询私有资源包 pageNum[{}] pageSize[{}]", callerService, effectivePageNum,
                effectivePageSize);
        PageUtil.startPage(effectivePageNum, effectivePageSize);
        PrivatePackageQuery query = PrivatePackageQuery.builder()
                .callerService(callerService)
                .businessType(businessType)
                .status(status)
                .beginTime(toInstant(beginTime))
                .endTime(toInstant(endTime))
                .build();
        List<PrivatePackageResult> results = privatePackageAppService.search(query);
        PageResult<PrivatePackageObjectResponse> pageResult = getPageResult(
                PageUtil.convert(results, PrivatePackageWebAssembler::toServiceResponse));
        int responsePageNum = effectivePageNum;
        int responsePageSize = effectivePageSize;
        if (results instanceof Page<?> page) {
            responsePageNum = page.getPageNum();
            responsePageSize = page.getPageSize();
        }
        return PrivatePackagePageResponse.builder()
                .total(pageResult.getTotal())
                .pageNum(responsePageNum)
                .pageSize(responsePageSize)
                .items(pageResult.getItems())
                .build();
    }

    private Instant toInstant(Long epochMilli) {
        return epochMilli == null ? null : Instant.ofEpochMilli(epochMilli);
    }

}
