package net.hwyz.iov.cloud.edd.oss.service.adapter.web;

import com.github.pagehelper.PageHelper;
import net.hwyz.iov.cloud.edd.oss.api.vo.request.GenerateVideoUploadRequest;
import net.hwyz.iov.cloud.edd.oss.api.vo.request.VideoCoverUploadRequest;
import net.hwyz.iov.cloud.edd.oss.service.adapter.web.controller.mpt.MptVideoController;
import net.hwyz.iov.cloud.edd.oss.service.adapter.web.vo.request.VideoObjectQueryRequest;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd.CompleteVideoUploadCmd;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd.GenerateVideoUploadCmd;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.query.VideoObjectQuery;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.VideoObjectResult;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.VideoUploadResult;
import net.hwyz.iov.cloud.edd.oss.service.application.service.VideoAppService;
import net.hwyz.iov.cloud.edd.oss.service.common.exception.OssErrorCode;
import net.hwyz.iov.cloud.edd.oss.service.common.exception.OssException;
import net.hwyz.iov.cloud.edd.oss.service.common.exception.OssExceptionHandler;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.ImageMimeType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoMimeType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoStatus;
import net.hwyz.iov.cloud.framework.audit.annotation.Log;
import net.hwyz.iov.cloud.framework.audit.enums.BusinessType;
import net.hwyz.iov.cloud.framework.security.annotation.RequiresPermissions;
import net.hwyz.iov.cloud.framework.web.context.SecurityContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MPT Video API 控制器测试（EDD-OSS-DSN-CR-004 §8.2）。
 *
 * @author hwyz_leo
 */
class MptVideoControllerTest {

    private static final String BASE_PATH = "/api/mpt/video/v1/objects";
    private static final String OBJECT_ID = "2d27a68e-2ee6-4a0e-a15f-fca2a451a7a3";
    private static final String VIDEO_KEY = "videos/edd-oss/" + OBJECT_ID + ".mp4";
    private static final String UPLOAD_BODY = "{\"originalFilename\":\"model-x-ad.mp4\","
            + "\"contentType\":\"video/mp4\",\"size\":314572800}";

    private VideoAppService videoAppService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        videoAppService = mock(VideoAppService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new MptVideoController(videoAppService))
                .setControllerAdvice(new OssExceptionHandler())
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.remove();
        PageHelper.clearPage();
    }

    @Test
    @DisplayName("列表返回 ApiResponse<PageResult<VideoObjectResponse>>")
    void list() throws Exception {
        when(videoAppService.search(any(VideoObjectQuery.class)))
                .thenReturn(List.of(result(VideoStatus.UPLOADED), result(VideoStatus.PENDING)));
        mockMvc.perform(get(BASE_PATH + "/list").param("pageNum", "1").param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("000000"))
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.total").value(2));
        ArgumentCaptor<VideoObjectQuery> captor = ArgumentCaptor.forClass(VideoObjectQuery.class);
        verify(videoAppService).search(captor.capture());
        assertNull(captor.getValue().getStatus());
    }

    @Test
    @DisplayName("详情：不存在返回 404 OSS-811030")
    void detailNotFound() throws Exception {
        when(videoAppService.detail("missing")).thenThrow(new OssException(OssErrorCode.VIDEO_NOT_FOUND));
        mockMvc.perform(get(BASE_PATH + "/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(OssErrorCode.VIDEO_NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("详情：返回封面信息与公开访问地址")
    void detail() throws Exception {
        when(videoAppService.detail(OBJECT_ID)).thenReturn(result(VideoStatus.UPLOADED));
        mockMvc.perform(get(BASE_PATH + "/" + OBJECT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.objectId").value(OBJECT_ID))
                .andExpect(jsonPath("$.data.coverObjectKey").value("videos/edd-oss/" + OBJECT_ID + "/cover.jpg"))
                .andExpect(jsonPath("$.data.accessUrl").value("https://cdn/" + VIDEO_KEY));
    }

    @Test
    @DisplayName("预览：UPLOADED 可播放并返回播放与封面地址")
    void previewUploaded() throws Exception {
        when(videoAppService.detail(OBJECT_ID)).thenReturn(result(VideoStatus.UPLOADED));
        mockMvc.perform(get(BASE_PATH + "/" + OBJECT_ID + "/preview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.playable").value(true))
                .andExpect(jsonPath("$.data.playUrl").value("https://cdn/" + VIDEO_KEY))
                .andExpect(jsonPath("$.data.coverUrl").value("https://cdn/cover.jpg"))
                .andExpect(jsonPath("$.data.status").value("UPLOADED"));
    }

    @Test
    @DisplayName("预览：PENDING / DELETED 不可播放且不返回地址")
    void previewNotPlayable() throws Exception {
        when(videoAppService.detail(OBJECT_ID)).thenReturn(result(VideoStatus.PENDING));
        mockMvc.perform(get(BASE_PATH + "/" + OBJECT_ID + "/preview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.playable").value(false))
                .andExpect(jsonPath("$.data.playUrl").doesNotExist());
        when(videoAppService.detail(OBJECT_ID)).thenReturn(result(VideoStatus.DELETED));
        mockMvc.perform(get(BASE_PATH + "/" + OBJECT_ID + "/preview"))
                .andExpect(jsonPath("$.data.playable").value(false));
    }

    @Test
    @DisplayName("删除：操作人取自 SecurityUtils 并由应用层统一处理状态")
    void remove() throws Exception {
        SecurityContextHolder.setUserId("1001");
        SecurityContextHolder.setUserName("admin");
        mockMvc.perform(delete(BASE_PATH + "/" + OBJECT_ID)).andExpect(status().isOk());
        verify(videoAppService).delete(OBJECT_ID, "1001");
    }

    @Test
    @DisplayName("上传：服务端固定归属 edd-oss，不接收前端 serviceName")
    void generateUploadFixesServiceName() throws Exception {
        when(videoAppService.generate(any(GenerateVideoUploadCmd.class), eq(MptVideoController.MPT_SERVICE_NAME)))
                .thenReturn(VideoUploadResult.builder()
                        .objectId(OBJECT_ID)
                        .objectKey(VIDEO_KEY)
                        .uploadUrl("https://signed/video")
                        .uploadMode("PUT")
                        .expiresAt(Instant.ofEpochMilli(1762757400000L))
                        .maxSizeBytes(524288000L)
                        .build());
        mockMvc.perform(post(BASE_PATH + "/uploads").contentType(MediaType.APPLICATION_JSON)
                        .content(UPLOAD_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.objectId").value(OBJECT_ID))
                .andExpect(jsonPath("$.data.uploadMode").value("PUT"));
        ArgumentCaptor<GenerateVideoUploadCmd> captor = ArgumentCaptor.forClass(GenerateVideoUploadCmd.class);
        verify(videoAppService).generate(captor.capture(), eq("edd-oss"));
        assertNull(captor.getValue().getCoverOriginalFilename());
    }

    @Test
    @DisplayName("完成确认：固定归属 edd-oss，操作人取自 SecurityUtils")
    void completeUpload() throws Exception {
        SecurityContextHolder.setUserId("1001");
        SecurityContextHolder.setUserName("admin");
        when(videoAppService.complete(any(CompleteVideoUploadCmd.class))).thenReturn(result(VideoStatus.UPLOADED));
        mockMvc.perform(post(BASE_PATH + "/uploads/" + OBJECT_ID + "/complete"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("UPLOADED"));
        ArgumentCaptor<CompleteVideoUploadCmd> captor = ArgumentCaptor.forClass(CompleteVideoUploadCmd.class);
        verify(videoAppService).complete(captor.capture());
        assertEquals("edd-oss", captor.getValue().getCallerService());
        assertEquals("1001", captor.getValue().getOperator());
    }

    @Test
    @DisplayName("权限点与审计注解齐全")
    void permissionAndAuditAnnotations() throws Exception {
        assertPermission("list", VideoObjectQueryRequest.class, "oss:video:list");
        assertPermission("detail", String.class, "oss:video:query");
        assertPermission("preview", String.class, "oss:video:preview");
        assertPermission("remove", String.class, "oss:video:remove");
        assertPermission("generateUpload", GenerateVideoUploadRequest.class, "oss:video:upload");
        assertPermission("completeUpload", String.class, "oss:video:upload");
        assertEquals(BusinessType.DELETE, MptVideoController.class.getMethod("remove", String.class)
                .getAnnotation(Log.class).businessType());
        assertNotNull(MptVideoController.class.getMethod("generateUpload", GenerateVideoUploadRequest.class)
                .getAnnotation(Log.class));
        assertNotNull(MptVideoController.class.getMethod("completeUpload", String.class)
                .getAnnotation(Log.class));
    }

    @Test
    @DisplayName("上传请求中的封面映射为命令字段")
    void uploadWithCoverMapsDeclaration() throws Exception {
        String body = "{\"originalFilename\":\"model-x-ad.mp4\",\"contentType\":\"video/mp4\",\"size\":314572800,"
                + "\"cover\":{\"originalFilename\":\"cover.jpg\",\"contentType\":\"image/jpeg\","
                + "\"size\":204800}}";
        when(videoAppService.generate(any(GenerateVideoUploadCmd.class), eq("edd-oss")))
                .thenReturn(VideoUploadResult.builder()
                        .objectId(OBJECT_ID)
                        .objectKey(VIDEO_KEY)
                        .uploadUrl("https://signed/video")
                        .coverObjectKey("videos/edd-oss/" + OBJECT_ID + "/cover.jpg")
                        .coverUploadUrl("https://signed/cover")
                        .uploadMode("PUT")
                        .expiresAt(Instant.ofEpochMilli(1762757400000L))
                        .maxSizeBytes(524288000L)
                        .build());
        mockMvc.perform(post(BASE_PATH + "/uploads").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cover.uploadUrl").value("https://signed/cover"));
        ArgumentCaptor<GenerateVideoUploadCmd> captor = ArgumentCaptor.forClass(GenerateVideoUploadCmd.class);
        verify(videoAppService).generate(captor.capture(), eq("edd-oss"));
        assertEquals("cover.jpg", captor.getValue().getCoverOriginalFilename());
        assertEquals("image/jpeg", captor.getValue().getCoverContentType());
        assertEquals(204800L, captor.getValue().getCoverSize());
    }

    @Test
    @DisplayName("非法 video MIME 由应用层映射为 400 OSS-811026")
    void invalidVideoMimeErrorCode() throws Exception {
        when(videoAppService.generate(any(GenerateVideoUploadCmd.class), eq("edd-oss")))
                .thenThrow(new OssException(OssErrorCode.VIDEO_UNSUPPORTED_MIME));
        mockMvc.perform(post(BASE_PATH + "/uploads").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"originalFilename\":\"a.mov\",\"contentType\":\"video/quicktime\","
                                + "\"size\":1024}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("OSS-811026"));
    }

    private static void assertPermission(String method, Class<?> parameterType, String permission) throws Exception {
        RequiresPermissions annotation = MptVideoController.class.getMethod(method, parameterType)
                .getAnnotation(RequiresPermissions.class);
        assertNotNull(annotation);
        assertEquals(permission, annotation.value()[0]);
    }

    private static VideoObjectResult result(VideoStatus status) {
        boolean uploaded = status == VideoStatus.UPLOADED;
        return VideoObjectResult.builder()
                .objectId(OBJECT_ID)
                .serviceName("edd-oss")
                .originalFilename("model-x-ad.mp4")
                .objectKey(VIDEO_KEY)
                .provider("TENCENT_COS")
                .region("ap-shanghai")
                .bucketName("iov-public")
                .permission("PUBLIC_READ_PRIVATE_WRITE")
                .declaredContentType(VideoMimeType.MP4)
                .declaredSize(314572800L)
                .actualContentType(uploaded ? VideoMimeType.MP4 : null)
                .actualSize(uploaded ? 314572800L : null)
                .etag(uploaded ? "\"etag-video\"" : null)
                .accessUrl(uploaded ? "https://cdn/" + VIDEO_KEY : null)
                .coverObjectKey("videos/edd-oss/" + OBJECT_ID + "/cover.jpg")
                .coverContentType(ImageMimeType.IMAGE_JPEG)
                .coverSize(uploaded ? 204800L : null)
                .coverAccessUrl(uploaded ? "https://cdn/cover.jpg" : null)
                .status(status)
                .expireTime(Instant.ofEpochMilli(1762757400000L))
                .uploadTime(uploaded ? Instant.ofEpochMilli(1762750000000L) : null)
                .createBy("edd-oss")
                .createTime(Instant.ofEpochMilli(1762750000000L))
                .build();
    }

}
