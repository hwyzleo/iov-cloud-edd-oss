package net.hwyz.iov.cloud.edd.oss.api.service;

import net.hwyz.iov.cloud.edd.oss.api.fallback.PrivatePackageServiceFallbackFactory;
import net.hwyz.iov.cloud.edd.oss.api.vo.request.GeneratePrivatePackageUploadRequest;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.PrivatePackageDownloadUrlResponse;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.PrivatePackageObjectResponse;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.PrivatePackagePageResponse;
import net.hwyz.iov.cloud.edd.oss.api.vo.response.PrivatePackageUploadResponse;
import net.hwyz.iov.cloud.framework.common.constant.ServiceNameConstants;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 私有业务资源包服务接口（EDD-OSS-DSN-CR-005 §8.1）。
 * <p>
 * 仅允许内网业务服务通过 X-Caller-Service 调用；调用方不得持有 COS Secret
 * 或直连私有资源包 Bucket。EDD-OSS 只提供通用能力，不针对具体业务服务提供薄封装。
 *
 * @author hwyz_leo
 */
@FeignClient(contextId = "privatePackageService", value = ServiceNameConstants.EDD_OSS,
        path = "/api/service/private-package/v1", fallbackFactory = PrivatePackageServiceFallbackFactory.class)
public interface PrivatePackageService {

    /**
     * 申请私有资源包上传授权。
     *
     * @param request 上传申请
     * @return 上传参数
     */
    @PostMapping("/uploads")
    PrivatePackageUploadResponse generateUpload(@RequestBody GeneratePrivatePackageUploadRequest request);

    /**
     * 查询私有资源包登记事实。
     *
     * @param objectId 对象标识
     * @return 登记事实
     */
    @GetMapping("/objects/{objectId}")
    PrivatePackageObjectResponse getObject(@PathVariable("objectId") String objectId);

    /**
     * 完成私有资源包上传核验。
     *
     * @param objectId 对象标识
     * @return 已核验的登记事实
     */
    @PostMapping("/objects/{objectId}/complete")
    PrivatePackageObjectResponse completeUpload(@PathVariable("objectId") String objectId);

    /**
     * 申请短期下载地址。
     *
     * @param objectId 对象标识
     * @return 短期下载地址
     */
    @PostMapping("/objects/{objectId}/download-url")
    PrivatePackageDownloadUrlResponse generateDownloadUrl(@PathVariable("objectId") String objectId);

    /**
     * 调用方隔离的数据库分页查询。
     *
     * @param businessType 业务类型
     * @param status       状态
     * @param beginTime    授权时间下界（含），epoch milliseconds
     * @param endTime      授权时间上界（不含），epoch milliseconds
     * @param pageNum      页码，默认 1
     * @param pageSize     每页条数，默认 10，最大 100
     * @return 分页结果
     */
    @GetMapping("/objects")
    PrivatePackagePageResponse listObjects(@RequestParam(value = "businessType", required = false) String businessType,
                                           @RequestParam(value = "status", required = false) String status,
                                           @RequestParam(value = "beginTime", required = false) Long beginTime,
                                           @RequestParam(value = "endTime", required = false) Long endTime,
                                           @RequestParam(value = "pageNum", required = false) Integer pageNum,
                                           @RequestParam(value = "pageSize", required = false) Integer pageSize);

}
