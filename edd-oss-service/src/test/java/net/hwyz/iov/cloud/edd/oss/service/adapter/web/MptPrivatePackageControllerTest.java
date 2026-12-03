package net.hwyz.iov.cloud.edd.oss.service.adapter.web;

import com.github.pagehelper.PageHelper;
import net.hwyz.iov.cloud.edd.oss.service.adapter.web.controller.mpt.MptPrivatePackageController;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.query.PrivatePackageQuery;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.PrivatePackageDownloadUrlResult;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.PrivatePackageResult;
import net.hwyz.iov.cloud.edd.oss.service.application.service.PrivatePackageAppService;
import net.hwyz.iov.cloud.edd.oss.service.common.exception.OssErrorCode;
import net.hwyz.iov.cloud.edd.oss.service.common.exception.OssException;
import net.hwyz.iov.cloud.edd.oss.service.common.exception.OssExceptionHandler;
import net.hwyz.iov.cloud.framework.web.context.SecurityContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MPT PrivatePackage API 控制器测试（EDD-OSS-DSN-CR-005 §8.2）。
 *
 * @author hwyz_leo
 */
class MptPrivatePackageControllerTest {

    private static final String BASE_PATH = "/api/mpt/private-package/v1/objects";
    private static final String OBJECT_ID = "2d27a68e-2ee6-4a0e-a15f-fca2a451a7a3";

    private PrivatePackageAppService appService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        appService = mock(PrivatePackageAppService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new MptPrivatePackageController(appService))
                .setControllerAdvice(new OssExceptionHandler())
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.remove();
        PageHelper.clearPage();
    }

    @Test
    @DisplayName("列表返回 ApiResponse<PageResult<PrivatePackageObjectResponse>>")
    void list() throws Exception {
        when(appService.managementSearch(any(PrivatePackageQuery.class)))
                .thenReturn(List.of(result("UPLOADED"), result("AUTHORIZED")));
        mockMvc.perform(get(BASE_PATH + "/list").param("pageNum", "1").param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("000000"))
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.total").value(2));
        ArgumentCaptor<PrivatePackageQuery> captor = ArgumentCaptor.forClass(PrivatePackageQuery.class);
        verify(appService).managementSearch(captor.capture());
        assertNull(captor.getValue().getStatus());
    }

    @Test
    @DisplayName("列表透传管理端过滤条件（含 objectKey/requestId/授权时间）")
    void listPassesFilters() throws Exception {
        when(appService.managementSearch(any(PrivatePackageQuery.class))).thenReturn(List.of());
        mockMvc.perform(get(BASE_PATH + "/list")
                        .param("callerService", "edd-mdm")
                        .param("businessType", "MDM_VEHICLE_BODY_PACKAGE")
                        .param("status", "UPLOADED")
                        .param("objectKey", "packages/edd-mdm/x")
                        .param("requestId", "package-1")
                        .param("authorizedBeginTime", "1763250000000")
                        .param("authorizedEndTime", "1763253600000"))
                .andExpect(status().isOk());
        ArgumentCaptor<PrivatePackageQuery> captor = ArgumentCaptor.forClass(PrivatePackageQuery.class);
        verify(appService).managementSearch(captor.capture());
        assertEquals("edd-mdm", captor.getValue().getCallerService());
        assertEquals("UPLOADED", captor.getValue().getStatus());
        assertEquals("package-1", captor.getValue().getRequestId());
        assertEquals(Instant.ofEpochMilli(1763250000000L), captor.getValue().getBeginTime());
    }

    @Test
    @DisplayName("详情：不存在返回 404 OSS-811042")
    void detailNotFound() throws Exception {
        when(appService.managementDetail("missing"))
                .thenThrow(new OssException(OssErrorCode.PRIVATE_PACKAGE_NOT_FOUND));
        mockMvc.perform(get(BASE_PATH + "/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(OssErrorCode.PRIVATE_PACKAGE_NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("详情：返回管理审计字段，不返回 ZIP 正文或永久 URL")
    void detail() throws Exception {
        when(appService.managementDetail(OBJECT_ID)).thenReturn(result("DELETED"));
        mockMvc.perform(get(BASE_PATH + "/" + OBJECT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.objectId").value(OBJECT_ID))
                .andExpect(jsonPath("$.data.deleteBy").value("1001"))
                .andExpect(jsonPath("$.data.downloadUrl").doesNotExist())
                .andExpect(jsonPath("$.data.uploadUrl").doesNotExist());
    }

    @Test
    @DisplayName("下载地址：仅应用层 UPLOADED 可签发，失败映射 409")
    void downloadUrl() throws Exception {
        when(appService.managementDownloadUrl(OBJECT_ID))
                .thenReturn(PrivatePackageDownloadUrlResult.builder()
                        .objectId(OBJECT_ID)
                        .downloadUrl("https://signed/get")
                        .expiresAt(Instant.ofEpochMilli(1763250300000L))
                        .build());
        mockMvc.perform(post(BASE_PATH + "/" + OBJECT_ID + "/download-url"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.downloadUrl").value("https://signed/get"));

        when(appService.managementDownloadUrl(OBJECT_ID))
                .thenThrow(new OssException(OssErrorCode.PRIVATE_PACKAGE_STATE_CONFLICT));
        mockMvc.perform(post(BASE_PATH + "/" + OBJECT_ID + "/download-url"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(OssErrorCode.PRIVATE_PACKAGE_STATE_CONFLICT.getCode()));
    }

    @Test
    @DisplayName("删除：操作人取自 SecurityUtils，不接收请求体操作人")
    void remove() throws Exception {
        SecurityContextHolder.setUserId("1001");
        SecurityContextHolder.setUserName("admin");
        mockMvc.perform(delete(BASE_PATH + "/" + OBJECT_ID)).andExpect(status().isOk());
        verify(appService).delete(OBJECT_ID, "1001");
    }

    private PrivatePackageResult result(String status) {
        return PrivatePackageResult.builder()
                .objectId(OBJECT_ID)
                .businessType("MDM_VEHICLE_BODY_PACKAGE")
                .callerService("edd-mdm")
                .requestId("package-1")
                .objectKey("packages/edd-mdm/MDM_VEHICLE_BODY_PACKAGE/20261203/" + OBJECT_ID)
                .contentType("application/zip")
                .sizeBytes(1048576L)
                .actualSizeBytes("UPLOADED".equals(status) ? 1048576L : null)
                .sha256Hex("a".repeat(64))
                .actualSha256Hex("UPLOADED".equals(status) ? "a".repeat(64) : null)
                .etag("UPLOADED".equals(status) ? "\"etag\"" : null)
                .status(status)
                .authorizedAt(Instant.ofEpochMilli(1763250000000L))
                .uploadedAt("UPLOADED".equals(status) ? Instant.ofEpochMilli(1763250060000L) : null)
                .expiresAt(Instant.ofEpochMilli(1763250900000L))
                .deleteTime("DELETED".equals(status) ? Instant.ofEpochMilli(1763250300000L) : null)
                .deleteBy("DELETED".equals(status) ? "1001" : null)
                .build();
    }

}
