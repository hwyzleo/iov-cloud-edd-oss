package net.hwyz.iov.cloud.edd.oss.service.application;

import net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd.CompleteVideoUploadCmd;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd.GenerateVideoUploadCmd;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.query.VideoObjectQuery;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.VideoObjectResult;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.VideoUploadResult;
import net.hwyz.iov.cloud.edd.oss.service.application.port.gateway.ObjectStorageGateway;
import net.hwyz.iov.cloud.edd.oss.service.application.service.VideoAppService;
import net.hwyz.iov.cloud.edd.oss.service.common.exception.OssErrorCode;
import net.hwyz.iov.cloud.edd.oss.service.common.exception.OssException;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.aggregate.VideoObject;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.ImageMimeType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.ObjectAccessPermission;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.StorageProvider;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoMimeType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoStatus;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.query.VideoObjectSearchCriteria;
import net.hwyz.iov.cloud.edd.oss.service.domain.repository.VideoObjectRepository;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.config.CosProperties;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.config.VideoProperties;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.gateway.cos.CosObjectMetadata;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 视频对象应用服务单元测试（EDD-OSS-DSN-CR-004 §8、§9）。
 *
 * @author hwyz_leo
 */
class VideoAppServiceTest {

    private static final String CALLER = "otd-vso";
    private static final String MPT_CALLER = "edd-oss";
    private static final String OTHER_CALLER = "tsp-other";
    private static final String BUCKET = "iov-public-1253442587";
    private static final String REGION = "ap-shanghai";
    private static final String OBJECT_ID = "2d27a68e-2ee6-4a0e-a15f-fca2a451a7a3";
    private static final String VIDEO_KEY = "videos/otd-vso/" + OBJECT_ID + ".mp4";
    private static final String COVER_KEY = "videos/otd-vso/" + OBJECT_ID + "/cover.jpg";
    private static final String UPLOAD_URL = "https://signed.example.com/put-video";
    private static final String COVER_UPLOAD_URL = "https://signed.example.com/put-cover";
    private static final long VIDEO_SIZE = 314572800L;

    private VideoObjectRepository repository;
    private ObjectStorageGateway gateway;
    private VideoAppService videoAppService;

    @BeforeEach
    void setUp() {
        repository = mock(VideoObjectRepository.class);
        gateway = mock(ObjectStorageGateway.class);
        CosProperties cosProperties = new CosProperties();
        cosProperties.setRegion(REGION);
        cosProperties.setBucket(BUCKET);
        cosProperties.setSecretId("test-secret-id");
        cosProperties.setSecretKey("test-secret-key");
        VideoProperties videoProperties = new VideoProperties();
        videoAppService = new VideoAppService(repository, gateway, cosProperties, videoProperties);
        when(gateway.generateUploadUrl(anyString(), anyString(), anyString(), any())).thenReturn(UPLOAD_URL);
        when(gateway.buildPublicUrl(anyString(), anyString(), anyString()))
                .thenAnswer(invocation -> "https://cdn.example.com/" + invocation.getArgument(2));
        when(repository.insert(any(VideoObject.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    // ==================== 申请上传 ====================

    @Test
    @DisplayName("无封面申请：返回 objectId/objectKey/PUT URL/uploadMode/expiresAt/maxSizeBytes")
    void generateWithoutCover() {
        VideoUploadResult result = videoAppService.generate(videoCmd(), CALLER);
        assertNotNull(result.getObjectId());
        assertTrue(result.getObjectKey().matches("videos/otd-vso/[0-9a-f-]{36}\\.mp4"));
        assertEquals(UPLOAD_URL, result.getUploadUrl());
        assertEquals("PUT", result.getUploadMode());
        assertEquals(524288000L, result.getMaxSizeBytes());
        assertNull(result.getCoverObjectKey());
        assertNull(result.getCoverUploadUrl());
        long effectiveTtl = Duration.between(Instant.now(), result.getExpiresAt()).getSeconds();
        assertTrue(effectiveTtl >= 895 && effectiveTtl <= 900);
        ArgumentCaptor<VideoObject> captor = ArgumentCaptor.forClass(VideoObject.class);
        verify(repository).insert(captor.capture());
        assertEquals(VideoStatus.PENDING, captor.getValue().getStatus());
        assertEquals(BUCKET, captor.getValue().getBucketName());
        assertEquals(CALLER, captor.getValue().getServiceName());
        assertNull(captor.getValue().getCoverObjectKey());
    }

    @Test
    @DisplayName("含封面申请：视频与封面分别签名，返回封面对象键与 URL")
    void generateWithCover() {
        when(gateway.generateUploadUrl(eq(BUCKET), anyString(), eq("image/jpeg"), any()))
                .thenReturn(COVER_UPLOAD_URL);
        VideoUploadResult result = videoAppService.generate(videoCmdWithCover(), CALLER);
        assertTrue(result.getObjectKey().matches("videos/otd-vso/[0-9a-f-]{36}\\.mp4"));
        assertTrue(result.getCoverObjectKey().matches("videos/otd-vso/[0-9a-f-]{36}/cover\\.jpg"));
        assertEquals(COVER_UPLOAD_URL, result.getCoverUploadUrl());
        ArgumentCaptor<VideoObject> captor = ArgumentCaptor.forClass(VideoObject.class);
        verify(repository).insert(captor.capture());
        assertEquals(ImageMimeType.IMAGE_JPEG, captor.getValue().getCoverContentType());
        assertTrue(captor.getValue().hasCover());
        assertNull(captor.getValue().getCoverSize());
        assertNull(captor.getValue().getCoverEtag());
    }

    @Test
    @DisplayName("非法格式、扩展名不一致、大小非法、封面非法分别返回 811026～811029，且不签名不插库")
    void rejectInvalidDeclarations() {
        assertGenerateFailure(cmd("a.mov", "video/quicktime", 1024L, null), OssErrorCode.VIDEO_UNSUPPORTED_MIME);
        assertGenerateFailure(cmd("a.webm", "video/mp4", 1024L, null),
                OssErrorCode.VIDEO_MIME_EXTENSION_MISMATCH);
        assertGenerateFailure(cmd("a.mp4", "video/mp4", 0L, null), OssErrorCode.VIDEO_INVALID_DECLARED_SIZE);
        GenerateVideoUploadCmd badCover = cmd("a.mp4", "video/mp4", 1024L, null);
        badCover.setCoverOriginalFilename("cover.gif");
        badCover.setCoverContentType("image/gif");
        badCover.setCoverSize(1024L);
        assertGenerateFailure(badCover, OssErrorCode.VIDEO_COVER_INVALID);
        verifyNoInteractions(gateway);
        verify(repository, never()).insert(any(VideoObject.class));
    }

    @Test
    @DisplayName("签名失败不插库、不返回 URL")
    void signingFailureDoesNotInsert() {
        when(gateway.generateUploadUrl(anyString(), anyString(), anyString(), any()))
                .thenThrow(new OssException(OssErrorCode.STORAGE_ERROR));
        OssException exception = assertThrows(OssException.class,
                () -> videoAppService.generate(videoCmd(), CALLER));
        assertEquals(OssErrorCode.STORAGE_ERROR, exception.getErrorCode());
        verify(repository, never()).insert(any(VideoObject.class));
    }

    @Test
    @DisplayName("数据库唯一键持续冲突时返回 811016，且不返回 URL")
    void duplicateKeyExhaustedReturnsInternalError() {
        when(repository.insert(any(VideoObject.class))).thenThrow(new DuplicateKeyException("dup"));
        OssException exception = assertThrows(OssException.class,
                () -> videoAppService.generate(videoCmd(), CALLER));
        assertEquals(OssErrorCode.INTERNAL_ERROR, exception.getErrorCode());
    }

    @Test
    @DisplayName("第二轮唯一键冲突后可重新生成 objectId 并成功插入")
    void duplicateKeyRetriedOnce() {
        when(repository.insert(any(VideoObject.class)))
                .thenThrow(new DuplicateKeyException("dup"))
                .thenAnswer(invocation -> invocation.getArgument(0));
        VideoUploadResult result = videoAppService.generate(videoCmd(), CALLER);
        assertNotNull(result.getObjectId());
        verify(repository, org.mockito.Mockito.times(2)).insert(any(VideoObject.class));
    }

    // ==================== 完成确认 ====================

    @Test
    @DisplayName("视频 HEAD 一致：置为 UPLOADED 并返回公开访问地址")
    void completeWithoutCover() {
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(pendingWithoutCover()));
        when(gateway.headObject(BUCKET, VIDEO_KEY)).thenReturn(videoMetadata(VIDEO_SIZE, "video/mp4"));
        when(repository.updatePendingToUploaded(any(VideoObject.class))).thenReturn(true);
        VideoObjectResult result = videoAppService.complete(completeCmd());
        assertEquals(VideoStatus.UPLOADED, result.getStatus());
        assertEquals(VIDEO_SIZE, result.getActualSize());
        assertEquals("https://cdn.example.com/" + VIDEO_KEY, result.getAccessUrl());
        assertNull(result.getCoverAccessUrl());
        ArgumentCaptor<VideoObject> captor = ArgumentCaptor.forClass(VideoObject.class);
        verify(repository).updatePendingToUploaded(captor.capture());
        assertEquals("video/mp4", captor.getValue().getActualContentType().getValue());
    }

    @Test
    @DisplayName("含封面视频：视频与封面均 HEAD 通过后才置为 UPLOADED，并返回封面地址")
    void completeWithCover() {
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(pendingWithCover()));
        when(gateway.headObject(BUCKET, VIDEO_KEY)).thenReturn(videoMetadata(VIDEO_SIZE, "video/mp4"));
        when(gateway.headObject(BUCKET, COVER_KEY)).thenReturn(coverMetadata(204800L, "image/jpeg"));
        when(repository.updatePendingToUploaded(any(VideoObject.class))).thenReturn(true);
        VideoObjectResult result = videoAppService.complete(completeCmd());
        assertEquals(VideoStatus.UPLOADED, result.getStatus());
        assertEquals(204800L, result.getCoverSize());
        assertEquals("https://cdn.example.com/" + COVER_KEY, result.getCoverAccessUrl());
        verify(gateway).headObject(BUCKET, VIDEO_KEY);
        verify(gateway).headObject(BUCKET, COVER_KEY);
    }

    @Test
    @DisplayName("视频对象尚不存在返回 811033，保持 PENDING 且不条件更新")
    void completeObjectMissing() {
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(pendingWithoutCover()));
        when(gateway.headObject(BUCKET, VIDEO_KEY)).thenReturn(null);
        assertCompleteFailure(OssErrorCode.VIDEO_NOT_UPLOADED);
        verify(repository, never()).updatePendingToUploaded(any(VideoObject.class));
        verify(gateway, never()).deleteObject(anyString(), anyString());
    }

    @Test
    @DisplayName("视频实际大小非法：删除非法对象、保持 PENDING 并返回 811034")
    void completeActualSizeInvalid() {
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(pendingWithCover()));
        when(gateway.headObject(BUCKET, VIDEO_KEY)).thenReturn(videoMetadata(0L, "video/mp4"));
        assertCompleteFailure(OssErrorCode.VIDEO_ACTUAL_SIZE_INVALID);
        verify(gateway).deleteObject(BUCKET, VIDEO_KEY);
        verify(gateway).deleteObject(BUCKET, COVER_KEY);
        verify(repository, never()).updatePendingToUploaded(any(VideoObject.class));
    }

    @Test
    @DisplayName("视频实际 MIME 不一致：删除非法对象、保持 PENDING 并返回 811035")
    void completeActualMimeInvalid() {
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(pendingWithoutCover()));
        when(gateway.headObject(BUCKET, VIDEO_KEY))
                .thenReturn(videoMetadata(VIDEO_SIZE, "application/octet-stream"));
        assertCompleteFailure(OssErrorCode.VIDEO_ACTUAL_MIME_INVALID);
        verify(gateway).deleteObject(BUCKET, VIDEO_KEY);
        verify(repository, never()).updatePendingToUploaded(any(VideoObject.class));
    }

    @Test
    @DisplayName("封面对象缺失：删除视频对象、保持 PENDING 并返回 811036")
    void completeCoverMissing() {
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(pendingWithCover()));
        when(gateway.headObject(BUCKET, VIDEO_KEY)).thenReturn(videoMetadata(VIDEO_SIZE, "video/mp4"));
        when(gateway.headObject(BUCKET, COVER_KEY)).thenReturn(null);
        assertCompleteFailure(OssErrorCode.VIDEO_COVER_INVALID_ACTUAL);
        verify(gateway).deleteObject(BUCKET, VIDEO_KEY);
    }

    @Test
    @DisplayName("封面实际 MIME 非法：删除视频与封面、保持 PENDING 并返回 811036")
    void completeCoverInvalid() {
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(pendingWithCover()));
        when(gateway.headObject(BUCKET, VIDEO_KEY)).thenReturn(videoMetadata(VIDEO_SIZE, "video/mp4"));
        when(gateway.headObject(BUCKET, COVER_KEY)).thenReturn(coverMetadata(204800L, "image/png"));
        assertCompleteFailure(OssErrorCode.VIDEO_COVER_INVALID_ACTUAL);
        verify(gateway).deleteObject(BUCKET, VIDEO_KEY);
        verify(gateway).deleteObject(BUCKET, COVER_KEY);
    }

    @Test
    @DisplayName("已过期 PENDING 收到 complete：不 HEAD，返回 811031")
    void completeExpired() {
        VideoObject expired = restore(VideoStatus.PENDING, false, Instant.now().minusSeconds(1), null);
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(expired));
        assertCompleteFailure(OssErrorCode.VIDEO_UPLOAD_EXPIRED);
        verify(gateway, never()).headObject(anyString(), anyString());
    }

    @Test
    @DisplayName("登记不存在或跨调用方：返回 811030，不 HEAD 且不泄露元数据")
    void completeNotOwnedOrNotFound() {
        when(repository.findByObjectId("missing")).thenReturn(Optional.empty());
        OssException notFound = assertThrows(OssException.class, () -> videoAppService.complete(
                CompleteVideoUploadCmd.builder().objectId("missing").callerService(CALLER).build()));
        assertEquals(OssErrorCode.VIDEO_NOT_FOUND, notFound.getErrorCode());

        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(pendingWithoutCover()));
        OssException notOwner = assertThrows(OssException.class, () -> videoAppService.complete(
                CompleteVideoUploadCmd.builder().objectId(OBJECT_ID).callerService(OTHER_CALLER).build()));
        assertEquals(OssErrorCode.VIDEO_NOT_FOUND, notOwner.getErrorCode());
        verify(gateway, never()).headObject(anyString(), anyString());
    }

    @Test
    @DisplayName("已 DELETED 对象拒绝 complete，返回 811032")
    void completeDeleted() {
        VideoObject deleted = restore(VideoStatus.DELETED, false, Instant.now().minusSeconds(1), null);
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(deleted));
        assertCompleteFailure(OssErrorCode.VIDEO_STATE_CONFLICT);
        verify(gateway, never()).headObject(anyString(), anyString());
    }

    @Test
    @DisplayName("已 UPLOADED 重复 complete 幂等返回，不再 HEAD")
    void completeIdempotent() {
        VideoObject uploaded = restore(VideoStatus.UPLOADED, true, Instant.now().plusSeconds(900),
                Instant.now().minusSeconds(60));
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(uploaded));
        VideoObjectResult result = videoAppService.complete(completeCmd());
        assertEquals(VideoStatus.UPLOADED, result.getStatus());
        verify(gateway, never()).headObject(anyString(), anyString());
        verify(repository, never()).updatePendingToUploaded(any(VideoObject.class));
    }

    @Test
    @DisplayName("条件更新失败但并发已置为 UPLOADED：按幂等返回最新事实")
    void completeConcurrentSuccess() {
        VideoObject uploaded = restore(VideoStatus.UPLOADED, true, Instant.now().plusSeconds(900),
                Instant.now().minusSeconds(60));
        when(repository.findByObjectId(OBJECT_ID))
                .thenReturn(Optional.of(pendingWithoutCover()), Optional.of(uploaded));
        when(gateway.headObject(BUCKET, VIDEO_KEY)).thenReturn(videoMetadata(VIDEO_SIZE, "video/mp4"));
        when(repository.updatePendingToUploaded(any(VideoObject.class))).thenReturn(false);
        VideoObjectResult result = videoAppService.complete(completeCmd());
        assertEquals(VideoStatus.UPLOADED, result.getStatus());
    }

    @Test
    @DisplayName("条件更新失败且仍为 PENDING：返回 811011")
    void completeConcurrentConflict() {
        when(repository.findByObjectId(OBJECT_ID))
                .thenReturn(Optional.of(pendingWithoutCover()), Optional.of(pendingWithoutCover()));
        when(gateway.headObject(BUCKET, VIDEO_KEY)).thenReturn(videoMetadata(VIDEO_SIZE, "video/mp4"));
        when(repository.updatePendingToUploaded(any(VideoObject.class))).thenReturn(false);
        assertCompleteFailure(OssErrorCode.CONCURRENT_CONFLICT);
    }

    @Test
    @DisplayName("HEAD 临时故障返回 811017，不置 UPLOADED，可用原 objectId 重试")
    void completeStorageTemporaryFailure() {
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(pendingWithoutCover()));
        when(gateway.headObject(BUCKET, VIDEO_KEY)).thenThrow(new OssException(OssErrorCode.STORAGE_ERROR));
        assertCompleteFailure(OssErrorCode.STORAGE_ERROR);
        verify(repository, never()).updatePendingToUploaded(any(VideoObject.class));
    }

    @Test
    @DisplayName("MPT 固定归属 edd-oss 可完成自己创建的 PENDING 对象")
    void completeMptOwned() {
        VideoObject mptObject = restore("edd-oss", VideoStatus.PENDING, false, Instant.now().plusSeconds(900), null);
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(mptObject));
        when(gateway.headObject(BUCKET, mptObject.getObjectKey()))
                .thenReturn(videoMetadata(VIDEO_SIZE, "video/mp4"));
        when(repository.updatePendingToUploaded(any(VideoObject.class))).thenReturn(true);
        VideoObjectResult result = videoAppService.complete(CompleteVideoUploadCmd.builder()
                .objectId(OBJECT_ID).callerService(MPT_CALLER).operator("1001").build());
        assertEquals(VideoStatus.UPLOADED, result.getStatus());
        assertEquals("1001", result.getModifyBy());
    }

    // ==================== 删除 ====================

    @Test
    @DisplayName("删除 UPLOADED：先删 COS 视频与封面，再条件更新 DELETED")
    void deleteUploaded() {
        VideoObject uploaded = restore(VideoStatus.UPLOADED, true, Instant.now().plusSeconds(900), Instant.now());
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(uploaded));
        when(repository.updateUploadedToDeleted(any(VideoObject.class))).thenReturn(true);
        videoAppService.delete(OBJECT_ID, "1001");
        verify(gateway).deleteObject(BUCKET, VIDEO_KEY);
        verify(gateway).deleteObject(BUCKET, COVER_KEY);
        ArgumentCaptor<VideoObject> captor = ArgumentCaptor.forClass(VideoObject.class);
        verify(repository).updateUploadedToDeleted(captor.capture());
        assertEquals(VideoStatus.DELETED, captor.getValue().getStatus());
        assertEquals("1001", captor.getValue().getDeleteBy());
    }

    @Test
    @DisplayName("删除 PENDING：COS 幂等删除后条件更新 DELETED（BUGFIX-001 语义）")
    void deletePending() {
        VideoObject pending = restore(VideoStatus.PENDING, false, Instant.now().plusSeconds(900), null);
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(pending));
        when(repository.updatePendingToDeleted(any(VideoObject.class))).thenReturn(true);
        videoAppService.delete(OBJECT_ID, "1001");
        verify(gateway).deleteObject(BUCKET, VIDEO_KEY);
        verify(repository).updatePendingToDeleted(any(VideoObject.class));
        verify(repository, never()).updateUploadedToDeleted(any(VideoObject.class));
    }

    @Test
    @DisplayName("DELETED 重复删除幂等成功，不访问 COS")
    void deleteIdempotent() {
        VideoObject deleted = restore(VideoStatus.DELETED, false, Instant.now().minusSeconds(1), Instant.now());
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(deleted));
        videoAppService.delete(OBJECT_ID, "1001");
        verifyNoInteractions(gateway);
        verify(repository, never()).updatePendingToDeleted(any(VideoObject.class));
        verify(repository, never()).updateUploadedToDeleted(any(VideoObject.class));
    }

    @Test
    @DisplayName("登记不存在返回 811030")
    void deleteNotFound() {
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.empty());
        OssException exception = assertThrows(OssException.class, () -> videoAppService.delete(OBJECT_ID, "1001"));
        assertEquals(OssErrorCode.VIDEO_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    @DisplayName("COS 删除失败返回 811017，记录保持 UPLOADED")
    void deleteStorageFailure() {
        VideoObject uploaded = restore(VideoStatus.UPLOADED, false, Instant.now().plusSeconds(900), Instant.now());
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(uploaded));
        org.mockito.Mockito.doThrow(new OssException(OssErrorCode.STORAGE_ERROR))
                .when(gateway).deleteObject(BUCKET, VIDEO_KEY);
        OssException exception = assertThrows(OssException.class, () -> videoAppService.delete(OBJECT_ID, "1001"));
        assertEquals(OssErrorCode.STORAGE_ERROR, exception.getErrorCode());
        verify(repository, never()).updateUploadedToDeleted(any(VideoObject.class));
    }

    @Test
    @DisplayName("条件更新失败但并发已完成删除：按幂等成功返回")
    void deleteConcurrentDeleted() {
        VideoObject uploaded = restore(VideoStatus.UPLOADED, false, Instant.now().plusSeconds(900), Instant.now());
        VideoObject deleted = restore(VideoStatus.DELETED, false, Instant.now().minusSeconds(1), Instant.now());
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(uploaded), Optional.of(deleted));
        when(repository.updateUploadedToDeleted(any(VideoObject.class))).thenReturn(false);
        videoAppService.delete(OBJECT_ID, "1001");
    }

    @Test
    @DisplayName("条件更新失败且未删除：返回 811011")
    void deleteConcurrentConflict() {
        VideoObject uploaded = restore(VideoStatus.UPLOADED, false, Instant.now().plusSeconds(900), Instant.now());
        VideoObject stillUploaded = restore(VideoStatus.UPLOADED, false, Instant.now().plusSeconds(900),
                Instant.now());
        when(repository.findByObjectId(OBJECT_ID))
                .thenReturn(Optional.of(uploaded), Optional.of(stillUploaded));
        when(repository.updateUploadedToDeleted(any(VideoObject.class))).thenReturn(false);
        OssException exception = assertThrows(OssException.class, () -> videoAppService.delete(OBJECT_ID, "1001"));
        assertEquals(OssErrorCode.CONCURRENT_CONFLICT, exception.getErrorCode());
    }

    // ==================== 详情与查询 ====================

    @Test
    @DisplayName("详情：UPLOADED 计算公开播放与封面地址，PENDING 不返回地址")
    void detailAccessUrlSemantics() {
        VideoObject uploaded = restore(VideoStatus.UPLOADED, true, Instant.now().plusSeconds(900), Instant.now());
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(uploaded));
        VideoObjectResult uploadedResult = videoAppService.detail(OBJECT_ID);
        assertEquals("https://cdn.example.com/" + VIDEO_KEY, uploadedResult.getAccessUrl());
        assertEquals("https://cdn.example.com/" + COVER_KEY, uploadedResult.getCoverAccessUrl());

        VideoObject pending = restore(VideoStatus.PENDING, true, Instant.now().plusSeconds(900), null);
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(pending));
        VideoObjectResult pendingResult = videoAppService.detail(OBJECT_ID);
        assertNull(pendingResult.getAccessUrl());
        assertNull(pendingResult.getCoverAccessUrl());
    }

    @Test
    @DisplayName("详情：不存在返回 811030")
    void detailNotFound() {
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.empty());
        OssException exception = assertThrows(OssException.class, () -> videoAppService.detail(OBJECT_ID));
        assertEquals(OssErrorCode.VIDEO_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    @DisplayName("分页查询传递过滤条件，缺省 status 由仓储解释为 PENDING+UPLOADED")
    void searchPassesCriteria() {
        when(repository.search(any(VideoObjectSearchCriteria.class))).thenReturn(List.of());
        VideoObjectQuery query = VideoObjectQuery.builder()
                .serviceName(" otd-vso ")
                .contentType("video/mp4")
                .objectKey(VIDEO_KEY)
                .originalFilename("model-x")
                .uploadBeginTime(Instant.parse("2026-12-01T00:00:00Z"))
                .uploadEndTime(Instant.parse("2026-12-03T00:00:00Z"))
                .build();
        videoAppService.search(query);
        ArgumentCaptor<VideoObjectSearchCriteria> captor =
                ArgumentCaptor.forClass(VideoObjectSearchCriteria.class);
        verify(repository).search(captor.capture());
        assertEquals("otd-vso", captor.getValue().getServiceName());
        assertNull(captor.getValue().getStatus());
        assertEquals("video/mp4", captor.getValue().getContentType());
        assertEquals(VIDEO_KEY, captor.getValue().getObjectKey());
    }

    @Test
    @DisplayName("非法状态或时间范围返回 811001，不查询数据库")
    void searchRejectsInvalidArguments() {
        VideoObjectQuery badStatus = VideoObjectQuery.builder().status("UNKNOWN").build();
        OssException statusException = assertThrows(OssException.class, () -> videoAppService.search(badStatus));
        assertEquals(OssErrorCode.PARAMETER_INVALID, statusException.getErrorCode());
        VideoObjectQuery badRange = VideoObjectQuery.builder()
                .uploadBeginTime(Instant.parse("2026-12-03T00:00:00Z"))
                .uploadEndTime(Instant.parse("2026-12-01T00:00:00Z"))
                .build();
        OssException rangeException = assertThrows(OssException.class, () -> videoAppService.search(badRange));
        assertEquals(OssErrorCode.PARAMETER_INVALID, rangeException.getErrorCode());
        verify(repository, never()).search(any(VideoObjectSearchCriteria.class));
    }

    // ==================== 辅助方法 ====================

    private void assertGenerateFailure(GenerateVideoUploadCmd cmd, OssErrorCode expected) {
        OssException exception = assertThrows(OssException.class, () -> videoAppService.generate(cmd, CALLER));
        assertEquals(expected, exception.getErrorCode());
    }

    private void assertCompleteFailure(OssErrorCode expected) {
        OssException exception = assertThrows(OssException.class,
                () -> videoAppService.complete(completeCmd()));
        assertEquals(expected, exception.getErrorCode());
    }

    private static CompleteVideoUploadCmd completeCmd() {
        return CompleteVideoUploadCmd.builder().objectId(OBJECT_ID).callerService(CALLER).build();
    }

    private static GenerateVideoUploadCmd videoCmd() {
        return cmd("model-x-ad.mp4", "video/mp4", VIDEO_SIZE, null);
    }

    private static GenerateVideoUploadCmd videoCmdWithCover() {
        return cmd("model-x-ad.mp4", "video/mp4", VIDEO_SIZE, "cover.jpg");
    }

    private static GenerateVideoUploadCmd cmd(String filename, String contentType, Long size, String coverName) {
        return GenerateVideoUploadCmd.builder()
                .originalFilename(filename)
                .contentType(contentType)
                .size(size)
                .coverOriginalFilename(coverName)
                .coverContentType(coverName == null ? null : "image/jpeg")
                .coverSize(coverName == null ? null : 204800L)
                .build();
    }

    private static CosObjectMetadata videoMetadata(long size, String contentType) {
        return CosObjectMetadata.builder().contentLength(size).contentType(contentType).etag("\"etag-video\"")
                .build();
    }

    private static CosObjectMetadata coverMetadata(long size, String contentType) {
        return CosObjectMetadata.builder().contentLength(size).contentType(contentType).etag("\"etag-cover\"")
                .build();
    }

    private static VideoObject pendingWithoutCover() {
        return restore(VideoStatus.PENDING, false, Instant.now().plusSeconds(900), null);
    }

    private static VideoObject pendingWithCover() {
        return restore(VideoStatus.PENDING, true, Instant.now().plusSeconds(900), null);
    }

    private static VideoObject restore(VideoStatus status, boolean cover, Instant expireTime, Instant uploadTime) {
        return restore(CALLER, status, cover, expireTime, uploadTime);
    }

    private static VideoObject restore(String serviceName, VideoStatus status, boolean cover, Instant expireTime,
                                       Instant uploadTime) {
        String videoKey = "videos/" + serviceName + "/" + OBJECT_ID + ".mp4";
        String coverKey = cover ? "videos/" + serviceName + "/" + OBJECT_ID + "/cover.jpg" : null;
        boolean uploaded = status == VideoStatus.UPLOADED;
        return VideoObject.restore(1L, OBJECT_ID, StorageProvider.TENCENT_COS, REGION, BUCKET, videoKey,
                serviceName, "model-x-ad.mp4", VideoMimeType.MP4, VIDEO_SIZE,
                uploaded ? VideoMimeType.MP4 : null, uploaded ? VIDEO_SIZE : null, uploaded ? "\"etag-video\"" : null,
                ObjectAccessPermission.PUBLIC_READ_PRIVATE_WRITE, status, expireTime, uploadTime,
                status == VideoStatus.DELETED ? Instant.now() : null,
                status == VideoStatus.DELETED ? "1001" : null, coverKey,
                cover ? ImageMimeType.IMAGE_JPEG : null, uploaded && cover ? 204800L : null,
                uploaded && cover ? "\"etag-cover\"" : null, 1, serviceName,
                Instant.now().minusSeconds(600), serviceName, Instant.now().minusSeconds(60));
    }

}
