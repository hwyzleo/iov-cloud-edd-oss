package net.hwyz.iov.cloud.edd.oss.service.adapter.web;

import net.hwyz.iov.cloud.edd.oss.service.adapter.web.controller.service.ServiceVideoController;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd.CompleteVideoUploadCmd;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd.GenerateVideoUploadCmd;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.VideoObjectResult;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.VideoUploadResult;
import net.hwyz.iov.cloud.edd.oss.service.application.service.VideoAppService;
import net.hwyz.iov.cloud.edd.oss.service.common.exception.OssErrorCode;
import net.hwyz.iov.cloud.edd.oss.service.common.exception.OssExceptionHandler;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.ImageMimeType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoMimeType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoStatus;
import net.hwyz.iov.cloud.framework.common.constant.CustomHeaders;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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
 * Service Video API 控制器测试（EDD-OSS-DSN-CR-004 §8.1）。
 *
 * @author hwyz_leo
 */
class ServiceVideoControllerTest {

    private static final String BASE_PATH = "/api/service/video/v1";
    private static final String CALLER = "otd-vso";
    private static final String OBJECT_ID = "2d27a68e-2ee6-4a0e-a15f-fca2a451a7a3";
    private static final String VIDEO_KEY = "videos/otd-vso/" + OBJECT_ID + ".mp4";
    private static final String UPLOAD_BODY = "{\"originalFilename\":\"model-x-ad.mp4\","
            + "\"contentType\":\"video/mp4\",\"size\":314572800,"
            + "\"cover\":{\"originalFilename\":\"cover.jpg\",\"contentType\":\"image/jpeg\",\"size\":204800}}";

    private VideoAppService videoAppService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        videoAppService = mock(VideoAppService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new ServiceVideoController(videoAppService))
                .setControllerAdvice(new OssExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("服务端路径与 Feign 客户端契约一致")
    void matchesFeignContractPaths() throws Exception {
        assertPostPath(net.hwyz.iov.cloud.edd.oss.api.service.VideoService.class, "generateUpload", "/uploads");
        assertPostPath(net.hwyz.iov.cloud.edd.oss.api.service.VideoService.class, "completeUpload",
                "/uploads/{objectId}/complete");
        assertPostPath(ServiceVideoController.class, "generateUpload", "/uploads");
        assertPostPath(ServiceVideoController.class, "completeUpload", "/uploads/{objectId}/complete");
        assertNull(findMethod(ServiceVideoController.class, "detail"));
        assertNull(findMethod(ServiceVideoController.class, "list"));
    }

    @Test
    @DisplayName("缺失 X-Caller-Service 返回 401 OSS-811006")
    void missingCallerHeader() throws Exception {
        mockMvc.perform(post(BASE_PATH + "/uploads").contentType(MediaType.APPLICATION_JSON)
                        .content(UPLOAD_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(OssErrorCode.INVALID_TOKEN.getCode()));
    }

    @Test
    @DisplayName("非法 X-Caller-Service 返回 400 OSS-811001")
    void invalidCallerHeader() throws Exception {
        mockMvc.perform(post(BASE_PATH + "/uploads")
                        .header(CustomHeaders.CALLER_SERVICE_NAME, "OTD_VSO")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPLOAD_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(OssErrorCode.PARAMETER_INVALID.getCode()));
    }

    @Test
    @DisplayName("申请上传：请求体映射为命令，封面可为空且不接收 serviceName")
    void generateUpload() throws Exception {
        when(videoAppService.generate(any(GenerateVideoUploadCmd.class), eq(CALLER)))
                .thenReturn(VideoUploadResult.builder()
                        .objectId(OBJECT_ID)
                        .objectKey(VIDEO_KEY)
                        .uploadUrl("https://signed/video")
                        .coverObjectKey("videos/otd-vso/" + OBJECT_ID + "/cover.jpg")
                        .coverUploadUrl("https://signed/cover")
                        .uploadMode("PUT")
                        .expiresAt(Instant.ofEpochMilli(1762757400000L))
                        .maxSizeBytes(524288000L)
                        .build());
        mockMvc.perform(post(BASE_PATH + "/uploads")
                        .header(CustomHeaders.CALLER_SERVICE_NAME, CALLER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPLOAD_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.objectId").value(OBJECT_ID))
                .andExpect(jsonPath("$.objectKey").value(VIDEO_KEY))
                .andExpect(jsonPath("$.uploadMode").value("PUT"))
                .andExpect(jsonPath("$.cover.objectKey").value("videos/otd-vso/" + OBJECT_ID + "/cover.jpg"))
                .andExpect(jsonPath("$.cover.uploadUrl").value("https://signed/cover"))
                .andExpect(jsonPath("$.maxSizeBytes").value(524288000L));
        ArgumentCaptor<GenerateVideoUploadCmd> captor = ArgumentCaptor.forClass(GenerateVideoUploadCmd.class);
        verify(videoAppService).generate(captor.capture(), eq(CALLER));
        assertEquals("model-x-ad.mp4", captor.getValue().getOriginalFilename());
        assertEquals("video/mp4", captor.getValue().getContentType());
        assertEquals(314572800L, captor.getValue().getSize());
        assertEquals("cover.jpg", captor.getValue().getCoverOriginalFilename());
        assertEquals("image/jpeg", captor.getValue().getCoverContentType());
        assertEquals(204800L, captor.getValue().getCoverSize());
    }

    @Test
    @DisplayName("完成确认：只返回对象事实与公开地址，不暴露审计字段与封面维护字段")
    void completeUpload() throws Exception {
        when(videoAppService.complete(any(CompleteVideoUploadCmd.class)))
                .thenReturn(VideoObjectResult.builder()
                        .objectId(OBJECT_ID)
                        .serviceName(CALLER)
                        .originalFilename("model-x-ad.mp4")
                        .objectKey(VIDEO_KEY)
                        .declaredContentType(VideoMimeType.MP4)
                        .declaredSize(314572800L)
                        .actualContentType(VideoMimeType.MP4)
                        .actualSize(314572800L)
                        .etag("\"etag-video\"")
                        .accessUrl("https://cdn/" + VIDEO_KEY)
                        .coverObjectKey("videos/otd-vso/" + OBJECT_ID + "/cover.jpg")
                        .coverContentType(ImageMimeType.IMAGE_JPEG)
                        .coverSize(204800L)
                        .coverAccessUrl("https://cdn/cover.jpg")
                        .status(VideoStatus.UPLOADED)
                        .uploadTime(Instant.ofEpochMilli(1762757400000L))
                        .createBy("system")
                        .createTime(Instant.ofEpochMilli(1762750000000L))
                        .build());
        mockMvc.perform(post(BASE_PATH + "/uploads/" + OBJECT_ID + "/complete")
                        .header(CustomHeaders.CALLER_SERVICE_NAME, CALLER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.objectId").value(OBJECT_ID))
                .andExpect(jsonPath("$.status").value("UPLOADED"))
                .andExpect(jsonPath("$.accessUrl").value("https://cdn/" + VIDEO_KEY))
                .andExpect(jsonPath("$.coverAccessUrl").value("https://cdn/cover.jpg"))
                .andExpect(jsonPath("$.coverObjectKey").doesNotExist())
                .andExpect(jsonPath("$.createBy").doesNotExist());
        ArgumentCaptor<CompleteVideoUploadCmd> captor = ArgumentCaptor.forClass(CompleteVideoUploadCmd.class);
        verify(videoAppService).complete(captor.capture());
        assertEquals(OBJECT_ID, captor.getValue().getObjectId());
        assertEquals(CALLER, captor.getValue().getCallerService());
        assertNull(captor.getValue().getOperator());
    }

    @Test
    @DisplayName("请求体非法返回 400 OSS-811001")
    void invalidBody() throws Exception {
        mockMvc.perform(post(BASE_PATH + "/uploads")
                        .header(CustomHeaders.CALLER_SERVICE_NAME, CALLER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"originalFilename\":\"\",\"contentType\":\"video/mp4\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(OssErrorCode.PARAMETER_INVALID.getCode()));
    }

    private static void assertPostPath(Class<?> type, String method, String path) {
        PostMapping mapping = findMethod(type, method).getAnnotation(PostMapping.class);
        assertNotNull(mapping);
        assertEquals(path, mapping.value()[0]);
    }

    private static java.lang.reflect.Method findMethod(Class<?> type, String name) {
        for (java.lang.reflect.Method method : type.getDeclaredMethods()) {
            if (method.getName().equals(name)) {
                return method;
            }
        }
        return null;
    }

    @SuppressWarnings("unused")
    private static void assertGetPath(Class<?> type, String method, String path) {
        GetMapping mapping = findMethod(type, method).getAnnotation(GetMapping.class);
        assertNotNull(mapping);
        assertEquals(path, mapping.value()[0]);
    }

}
