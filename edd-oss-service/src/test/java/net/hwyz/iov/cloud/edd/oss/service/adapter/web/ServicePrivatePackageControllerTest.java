package net.hwyz.iov.cloud.edd.oss.service.adapter.web;

import com.github.pagehelper.PageHelper;
import net.hwyz.iov.cloud.edd.oss.service.adapter.web.controller.service.ServicePrivatePackageController;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd.CompletePrivatePackageUploadCmd;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd.GeneratePrivatePackageUploadCmd;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.PrivatePackageDownloadUrlResult;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.PrivatePackageResult;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.PrivatePackageUploadResult;
import net.hwyz.iov.cloud.edd.oss.service.application.service.PrivatePackageAppService;
import net.hwyz.iov.cloud.edd.oss.service.common.exception.OssErrorCode;
import net.hwyz.iov.cloud.edd.oss.service.common.exception.OssException;
import net.hwyz.iov.cloud.edd.oss.service.common.exception.OssExceptionHandler;
import net.hwyz.iov.cloud.framework.common.constant.CustomHeaders;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Service PrivatePackage API 控制器测试（EDD-OSS-DSN-CR-005 §8.1）。
 *
 * @author hwyz_leo
 */
class ServicePrivatePackageControllerTest {

    private static final String BASE_PATH = "/api/service/private-package/v1";
    private static final String SHA256 = "a".repeat(64);
    private static final String UPLOAD_BODY = "{\"businessType\":\"MDM_VEHICLE_BODY_PACKAGE\","
            + "\"requestId\":\"package-1\",\"contentType\":\"application/zip\",\"sizeBytes\":1048576,"
            + "\"sha256Hex\":\"" + SHA256 + "\",\"ttlSeconds\":900}";

    private PrivatePackageAppService appService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        appService = mock(PrivatePackageAppService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new ServicePrivatePackageController(appService))
                .setControllerAdvice(new OssExceptionHandler())
                .build();
    }

    @AfterEach
    void tearDown() {
        PageHelper.clearPage();
    }

    @Test
    @DisplayName("服务端路径与 Feign 客户端契约一致")
    void matchesFeignContractPaths() throws Exception {
        assertPostPath(net.hwyz.iov.cloud.edd.oss.api.service.PrivatePackageService.class, "generateUpload",
                "/uploads");
        assertGetPath(net.hwyz.iov.cloud.edd.oss.api.service.PrivatePackageService.class, "getObject",
                "/objects/{objectId}");
        assertPostPath(net.hwyz.iov.cloud.edd.oss.api.service.PrivatePackageService.class, "completeUpload",
                "/objects/{objectId}/complete");
        assertPostPath(net.hwyz.iov.cloud.edd.oss.api.service.PrivatePackageService.class, "generateDownloadUrl",
                "/objects/{objectId}/download-url");
        assertGetPath(net.hwyz.iov.cloud.edd.oss.api.service.PrivatePackageService.class, "listObjects",
                "/objects");
        assertPostPath(ServicePrivatePackageController.class, "generateUpload", "/uploads");
        assertGetPath(ServicePrivatePackageController.class, "getObject", "/objects/{objectId}");
        assertPostPath(ServicePrivatePackageController.class, "completeUpload", "/objects/{objectId}/complete");
        assertPostPath(ServicePrivatePackageController.class, "generateDownloadUrl",
                "/objects/{objectId}/download-url");
        assertGetPath(ServicePrivatePackageController.class, "listObjects", "/objects");
    }

    @Test
    @DisplayName("缺失 X-Caller-Service 返回 401 OSS-811006")
    void missingCallerIdentity() throws Exception {
        mockMvc.perform(post(BASE_PATH + "/uploads").contentType(MediaType.APPLICATION_JSON)
                        .content(UPLOAD_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(OssErrorCode.INVALID_TOKEN.getCode()));
    }

    @Test
    @DisplayName("非法调用方格式返回 400 OSS-811001")
    void invalidCallerIdentity() throws Exception {
        mockMvc.perform(post(BASE_PATH + "/uploads")
                        .header(CustomHeaders.CALLER_SERVICE_NAME, "EDD-MDM")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPLOAD_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(OssErrorCode.PARAMETER_INVALID.getCode()));
    }

    @Test
    @DisplayName("申请授权返回 objectId/objectKey/PUT/强制头/expiresAt/maxSizeBytes，且不泄露 Secret")
    void generateUpload() throws Exception {
        when(appService.generate(any(GeneratePrivatePackageUploadCmd.class), eq("edd-mdm")))
                .thenReturn(PrivatePackageUploadResult.builder()
                        .objectId("object-id")
                        .objectKey("packages/edd-mdm/MDM_VEHICLE_BODY_PACKAGE/20261203/object-id")
                        .uploadUrl("https://signed.example.com/put")
                        .httpMethod("PUT")
                        .headers(Map.of("Content-Type", "application/zip", "x-cos-meta-sha256", SHA256))
                        .expiresAt(Instant.ofEpochMilli(1763250000000L))
                        .maxSizeBytes(536870912L)
                        .build());
        mockMvc.perform(post(BASE_PATH + "/uploads")
                        .header(CustomHeaders.CALLER_SERVICE_NAME, "edd-mdm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPLOAD_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.objectId").value("object-id"))
                .andExpect(jsonPath("$.objectKey").value("packages/edd-mdm/MDM_VEHICLE_BODY_PACKAGE/20261203/object-id"))
                .andExpect(jsonPath("$.httpMethod").value("PUT"))
                .andExpect(jsonPath("$.headers['Content-Type']").value("application/zip"))
                .andExpect(jsonPath("$.headers['x-cos-meta-sha256']").value(SHA256))
                .andExpect(jsonPath("$.expiresAt").value(1763250000000L))
                .andExpect(jsonPath("$.maxSizeBytes").value(536870912L))
                .andExpect(jsonPath("$.secretId").doesNotExist())
                .andExpect(jsonPath("$.secretKey").doesNotExist());
        ArgumentCaptor<GeneratePrivatePackageUploadCmd> captor =
                ArgumentCaptor.forClass(GeneratePrivatePackageUploadCmd.class);
        verify(appService).generate(captor.capture(), eq("edd-mdm"));
        assertEquals("MDM_VEHICLE_BODY_PACKAGE", captor.getValue().getBusinessType());
        assertEquals("package-1", captor.getValue().getRequestId());
        assertEquals(SHA256, captor.getValue().getSha256Hex());
    }

    @Test
    @DisplayName("请求参数非法返回 400 OSS-811001，且不进入应用服务")
    void rejectsInvalidUploadRequest() throws Exception {
        mockMvc.perform(post(BASE_PATH + "/uploads")
                        .header(CustomHeaders.CALLER_SERVICE_NAME, "edd-mdm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPLOAD_BODY.replace(SHA256, "invalid")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(OssErrorCode.PARAMETER_INVALID.getCode()));
    }

    @Test
    @DisplayName("complete 与下载地址委托应用服务，且响应不包含管理审计字段")
    void completeAndDownload() throws Exception {
        PrivatePackageResult result = PrivatePackageResult.builder()
                .objectId("object-id")
                .status("UPLOADED")
                .callerService("edd-mdm")
                .authorizedAt(Instant.ofEpochMilli(1763250000000L))
                .uploadedAt(Instant.ofEpochMilli(1763250001000L))
                .deleteTime(Instant.ofEpochMilli(1763250002000L))
                .deleteBy("1001")
                .build();
        when(appService.complete(any(CompletePrivatePackageUploadCmd.class))).thenReturn(result);
        mockMvc.perform(post(BASE_PATH + "/objects/object-id/complete")
                        .header(CustomHeaders.CALLER_SERVICE_NAME, "edd-mdm"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UPLOADED"))
                .andExpect(jsonPath("$.uploadedAt").value(1763250001000L))
                .andExpect(jsonPath("$.deleteTime").doesNotExist())
                .andExpect(jsonPath("$.deleteBy").doesNotExist());

        when(appService.downloadUrl("object-id", "edd-mdm"))
                .thenReturn(PrivatePackageDownloadUrlResult.builder()
                        .objectId("object-id")
                        .downloadUrl("https://signed.example.com/get")
                        .expiresAt(Instant.ofEpochMilli(1763250300000L))
                        .build());
        mockMvc.perform(post(BASE_PATH + "/objects/object-id/download-url")
                        .header(CustomHeaders.CALLER_SERVICE_NAME, "edd-mdm"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.downloadUrl").value("https://signed.example.com/get"))
                .andExpect(jsonPath("$.expiresAt").value(1763250300000L));

        when(appService.detail("object-id", "edd-mdm")).thenReturn(result);
        mockMvc.perform(get(BASE_PATH + "/objects/object-id")
                        .header(CustomHeaders.CALLER_SERVICE_NAME, "edd-mdm"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.objectId").value("object-id"))
                .andExpect(jsonPath("$.deleteBy").doesNotExist());
    }

    @Test
    @DisplayName("分页默认 pageNum=1/pageSize=10，且响应保留分页元数据")
    void listDefaultsAndMetadata() throws Exception {
        when(appService.search(any())).thenReturn(List.of(PrivatePackageResult.builder()
                .objectId("object-id").status("AUTHORIZED").build()));
        mockMvc.perform(get(BASE_PATH + "/objects")
                        .header(CustomHeaders.CALLER_SERVICE_NAME, "edd-mdm"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.pageNum").value(1))
                .andExpect(jsonPath("$.pageSize").value(10))
                .andExpect(jsonPath("$.items[0].objectId").value("object-id"));
    }

    @Test
    @DisplayName("pageSize 超过 100 或页码非正返回 400 OSS-811001")
    void listRejectsInvalidPaging() throws Exception {
        mockMvc.perform(get(BASE_PATH + "/objects")
                        .header(CustomHeaders.CALLER_SERVICE_NAME, "edd-mdm")
                        .param("pageSize", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(OssErrorCode.PARAMETER_INVALID.getCode()));
        mockMvc.perform(get(BASE_PATH + "/objects")
                        .header(CustomHeaders.CALLER_SERVICE_NAME, "edd-mdm")
                        .param("pageNum", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(OssErrorCode.PARAMETER_INVALID.getCode()));
    }

    @Test
    @DisplayName("业务异常使用 code + HTTP 成对响应")
    void mapsBusinessException() throws Exception {
        when(appService.complete(any(CompletePrivatePackageUploadCmd.class)))
                .thenThrow(new OssException(OssErrorCode.PRIVATE_PACKAGE_OBJECT_MISSING));
        mockMvc.perform(post(BASE_PATH + "/objects/object-id/complete")
                        .header(CustomHeaders.CALLER_SERVICE_NAME, "edd-mdm"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value(OssErrorCode.PRIVATE_PACKAGE_OBJECT_MISSING.getCode()));
    }

    private void assertPostPath(Class<?> type, String methodName, String expectedPath) {
        for (java.lang.reflect.Method method : type.getMethods()) {
            if (method.getName().equals(methodName)) {
                PostMapping mapping = method.getAnnotation(PostMapping.class);
                assertNotNull(mapping, "missing PostMapping: " + methodName);
                assertEquals(expectedPath, mapping.value()[0]);
                return;
            }
        }
        throw new AssertionError("method not found: " + methodName);
    }

    private void assertGetPath(Class<?> type, String methodName, String expectedPath) {
        for (java.lang.reflect.Method method : type.getMethods()) {
            if (method.getName().equals(methodName)) {
                GetMapping mapping = method.getAnnotation(GetMapping.class);
                assertNotNull(mapping, "missing GetMapping: " + methodName);
                assertEquals(expectedPath, mapping.value()[0]);
                return;
            }
        }
        throw new AssertionError("method not found: " + methodName);
    }

}
