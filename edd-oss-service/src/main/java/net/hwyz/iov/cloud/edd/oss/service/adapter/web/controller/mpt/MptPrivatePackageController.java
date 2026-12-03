package net.hwyz.iov.cloud.edd.oss.service.adapter.web.controller.mpt;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.PrivatePackageDownloadUrlResponse;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.PrivatePackageObjectResponse;
import net.hwyz.iov.cloud.edd.oss.service.adapter.web.assembler.PrivatePackageWebAssembler;
import net.hwyz.iov.cloud.edd.oss.service.adapter.web.vo.request.PrivatePackageObjectQueryRequest;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.query.PrivatePackageQuery;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.PrivatePackageResult;
import net.hwyz.iov.cloud.edd.oss.service.application.service.PrivatePackageAppService;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * MPT 私有资源包管理接口（EDD-OSS-DSN-CR-005 §8.2）。
 * <p>
 * 管理端治理固定走 MPT 权限点，操作人取自 SecurityUtils；列表使用数据库物理分页并默认排除 DELETED。
 * 私有对象不提供公有 URL、预览或播放，仅通过 download-url 返回短期 GET。
 *
 * @author hwyz_leo
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/mpt/private-package/v1/objects")
public class MptPrivatePackageController extends BaseController {

    private final PrivatePackageAppService privatePackageAppService;

    /**
     * 数据库分页查询私有资源包。
     *
     * @param request 查询条件
     * @return 分页结果
     */
    @RequiresPermissions("oss:private-package:list")
    @GetMapping("/list")
    public ApiResponse<PageResult<PrivatePackageObjectResponse>> list(PrivatePackageObjectQueryRequest request) {
        log.info("管理后台用户[{}]分页查询私有资源包", SecurityContextHolder.getUserName());
        startPage();
        PrivatePackageQuery query = PrivatePackageQuery.builder()
                .callerService(request.getCallerService())
                .businessType(request.getBusinessType())
                .status(request.getStatus())
                .objectKey(request.getObjectKey())
                .requestId(request.getRequestId())
                .beginTime(toInstant(request.getAuthorizedBeginTime()))
                .endTime(toInstant(request.getAuthorizedEndTime()))
                .build();
        List<PrivatePackageResult> results = privatePackageAppService.managementSearch(query);
        return ApiResponse.ok(getPageResult(
                PageUtil.convert(results, PrivatePackageWebAssembler::toManagementResponse)));
    }

    /**
     * 查询私有资源包详情。
     *
     * @param objectId 对象标识
     * @return 私有资源包
     */
    @RequiresPermissions("oss:private-package:query")
    @GetMapping("/{objectId}")
    public ApiResponse<PrivatePackageObjectResponse> detail(@PathVariable("objectId") String objectId) {
        log.info("管理后台用户[{}]查询私有资源包[{}]", SecurityContextHolder.getUserName(), objectId);
        return ApiResponse.ok(PrivatePackageWebAssembler.toManagementResponse(
                privatePackageAppService.managementDetail(objectId)));
    }

    /**
     * 签发受控短期下载地址（仅 UPLOADED 可签发）。
     *
     * @param objectId 对象标识
     * @return 短期下载地址
     */
    @Log(title = "私有资源包管理", businessType = BusinessType.OTHER)
    @RequiresPermissions("oss:private-package:download")
    @PostMapping("/{objectId}/download-url")
    public ApiResponse<PrivatePackageDownloadUrlResponse> downloadUrl(@PathVariable("objectId") String objectId) {
        log.info("管理后台用户[{}]申请私有资源包下载地址[{}]", SecurityContextHolder.getUserName(), objectId);
        return ApiResponse.ok(PrivatePackageWebAssembler.toResponse(
                privatePackageAppService.managementDownloadUrl(objectId)));
    }

    /**
     * 删除私有资源包（先删 COS 对象，成功后条件更新 DELETED）。
     *
     * @param objectId 对象标识
     * @return 结果
     */
    @Log(title = "私有资源包管理", businessType = BusinessType.DELETE)
    @RequiresPermissions("oss:private-package:remove")
    @DeleteMapping("/{objectId}")
    public ApiResponse<Void> remove(@PathVariable("objectId") String objectId) {
        String operator = currentOperator();
        log.info("管理后台用户[{}]删除私有资源包[{}]", SecurityContextHolder.getUserName(), objectId);
        privatePackageAppService.delete(objectId, operator);
        return ApiResponse.ok();
    }

    private String currentOperator() {
        Long operatorId = SecurityUtils.getUserId();
        return operatorId == null ? "unknown" : operatorId.toString();
    }

    private Instant toInstant(Long epochMilli) {
        return epochMilli == null ? null : Instant.ofEpochMilli(epochMilli);
    }

}
