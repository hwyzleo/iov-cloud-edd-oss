package net.hwyz.iov.cloud.edd.oss.service.application;

import net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd.CompletePrivatePackageUploadCmd;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.cmd.GeneratePrivatePackageUploadCmd;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.query.PrivatePackageQuery;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.PrivatePackageDownloadUrlResult;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.PrivatePackageResult;
import net.hwyz.iov.cloud.edd.oss.service.application.dto.result.PrivatePackageUploadResult;
import net.hwyz.iov.cloud.edd.oss.service.application.port.gateway.ObjectHeadMetadata;
import net.hwyz.iov.cloud.edd.oss.service.application.port.gateway.ObjectStorageGateway;
import net.hwyz.iov.cloud.edd.oss.service.application.service.PrivatePackageAppService;
import net.hwyz.iov.cloud.edd.oss.service.common.exception.OssErrorCode;
import net.hwyz.iov.cloud.edd.oss.service.common.exception.OssException;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.aggregate.PrivatePackageObject;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageBusinessType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageFailureReason;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageStatus;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.StorageProvider;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.query.PrivatePackageSearchCriteria;
import net.hwyz.iov.cloud.edd.oss.service.domain.repository.PrivatePackageRepository;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.config.CosProperties;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.config.PrivatePackageProperties;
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
 * 私有资源包应用服务单元测试（EDD-OSS-DSN-CR-005 §8、§9）。
 *
 * @author hwyz_leo
 */
class PrivatePackageAppServiceTest {

    private static final String CALLER = "edd-mdm";
    private static final String OTHER_CALLER = "edd-other";
    private static final String BUCKET = "iov-private-package-1253442587";
    private static final String REGION = "ap-guangzhou";
    private static final String SHA256 = "a".repeat(64);
    private static final String OBJECT_ID = "2d27a68e-2ee6-4a0e-a15f-fca2a451a7a3";
    private static final String OBJECT_KEY =
            "packages/edd-mdm/MDM_VEHICLE_BODY_PACKAGE/20261203/" + OBJECT_ID;

    private PrivatePackageRepository repository;
    private ObjectStorageGateway gateway;
    private PrivatePackageProperties properties;
    private PrivatePackageAppService appService;

    @BeforeEach
    void setUp() {
        repository = mock(PrivatePackageRepository.class);
        gateway = mock(ObjectStorageGateway.class);
        CosProperties cosProperties = new CosProperties();
        cosProperties.setRegion(REGION);
        cosProperties.setBucket("iov-public-1253442587");
        cosProperties.setSecretId("test-secret-id");
        cosProperties.setSecretKey("test-secret-key");
        properties = new PrivatePackageProperties();
        properties.setBucket(BUCKET);
        appService = new PrivatePackageAppService(repository, gateway, cosProperties, properties);
        when(gateway.generateUploadUrlWithMetadata(anyString(), anyString(), anyString(), anyString(), any()))
                .thenReturn("https://signed.example.com/put");
        when(repository.insert(any(PrivatePackageObject.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    // ==================== 授权 ====================

    @Test
    @DisplayName("申请授权返回 objectId/objectKey/PUT/两个强制头/原 expiresAt/maxSizeBytes")
    void generateAuthorizedUpload() {
        when(repository.findByRequest(CALLER, PrivatePackageBusinessType.MDM_VEHICLE_BODY_PACKAGE, "package-1"))
                .thenReturn(Optional.empty());
        PrivatePackageUploadResult result = appService.generate(validCmd(), CALLER);
        assertNotNull(result.getObjectId());
        assertTrue(result.getObjectKey().matches(
                "packages/edd-mdm/MDM_VEHICLE_BODY_PACKAGE/\\d{8}/"
                        + "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"));
        assertEquals("https://signed.example.com/put", result.getUploadUrl());
        assertEquals("PUT", result.getHttpMethod());
        assertEquals("application/zip", result.getHeaders().get(PrivatePackageAppService.HEADER_CONTENT_TYPE));
        assertEquals(SHA256, result.getHeaders().get(PrivatePackageAppService.HEADER_SHA256));
        assertEquals(536870912L, result.getMaxSizeBytes());
        long effectiveTtl = Duration.between(Instant.now(), result.getExpiresAt()).getSeconds();
        assertTrue(effectiveTtl >= 895 && effectiveTtl <= 900);
        ArgumentCaptor<PrivatePackageObject> captor = ArgumentCaptor.forClass(PrivatePackageObject.class);
        verify(repository).insert(captor.capture());
        assertEquals(PrivatePackageStatus.AUTHORIZED, captor.getValue().getStatus());
        assertEquals(BUCKET, captor.getValue().getBucketName());
        assertEquals(CALLER, captor.getValue().getCallerService());
        assertEquals("MDM_VEHICLE_BODY_PACKAGE", captor.getValue().getBusinessType().name());
    }

    @Test
    @DisplayName("同 requestId 同参数复用 objectId/objectKey/expiresAt，不延期不换 key")
    void reuseIdempotentAuthorization() {
        PrivatePackageObject existing = privatePackage(Instant.now());
        when(repository.findByRequest(CALLER, PrivatePackageBusinessType.MDM_VEHICLE_BODY_PACKAGE, "package-1"))
                .thenReturn(Optional.of(existing));
        PrivatePackageUploadResult result = appService.generate(validCmd(), CALLER);
        assertEquals(existing.getObjectId(), result.getObjectId());
        assertEquals(existing.getObjectKey(), result.getObjectKey());
        assertEquals(existing.getExpiresAt(), result.getExpiresAt());
        verify(gateway).generateUploadUrlWithMetadata(eq(BUCKET), eq(existing.getObjectKey()),
                eq("application/zip"), eq(SHA256), eq(existing.getExpiresAt()));
        verify(repository, never()).insert(any(PrivatePackageObject.class));
    }

    @Test
    @DisplayName("同 requestId 参数不一致返回 OSS-811044，且不签名不插库")
    void rejectIdempotencyConflict() {
        PrivatePackageObject existing = privatePackage(Instant.now());
        when(repository.findByRequest(CALLER, PrivatePackageBusinessType.MDM_VEHICLE_BODY_PACKAGE, "package-1"))
                .thenReturn(Optional.of(existing));
        GeneratePrivatePackageUploadCmd cmd = validCmd();
        cmd.setSha256Hex("b".repeat(64));
        OssException exception = assertThrows(OssException.class, () -> appService.generate(cmd, CALLER));
        assertEquals(OssErrorCode.PRIVATE_PACKAGE_IDEMPOTENCY_CONFLICT, exception.getErrorCode());
        verifyNoInteractions(gateway);
        verify(repository, never()).insert(any(PrivatePackageObject.class));
    }

    @Test
    @DisplayName("终态记录不得重新发放 PUT 凭证，返回 OSS-811045")
    void rejectTerminalStateAuthorization() {
        PrivatePackageObject uploaded = privatePackage(Instant.now());
        uploaded.markUploaded(1024L, SHA256, "\"etag\"", "application/zip", Instant.now());
        when(repository.findByRequest(CALLER, PrivatePackageBusinessType.MDM_VEHICLE_BODY_PACKAGE, "package-1"))
                .thenReturn(Optional.of(uploaded));
        OssException exception = assertThrows(OssException.class, () -> appService.generate(validCmd(), CALLER));
        assertEquals(OssErrorCode.PRIVATE_PACKAGE_STATE_CONFLICT, exception.getErrorCode());
        verifyNoInteractions(gateway);
    }

    @Test
    @DisplayName("同 requestId 对应已过期 AUTHORIZED：惰性转 EXPIRED 并返回 OSS-811045")
    void rejectExpiredAuthorization() {
        PrivatePackageObject expired = privatePackage(Instant.now().minusSeconds(1000));
        when(repository.findByRequest(CALLER, PrivatePackageBusinessType.MDM_VEHICLE_BODY_PACKAGE, "package-1"))
                .thenReturn(Optional.of(expired));
        when(repository.updateAuthorizedToExpired(expired)).thenReturn(true);
        OssException exception = assertThrows(OssException.class, () -> appService.generate(validCmd(), CALLER));
        assertEquals(OssErrorCode.PRIVATE_PACKAGE_STATE_CONFLICT, exception.getErrorCode());
        assertEquals(PrivatePackageStatus.EXPIRED, expired.getStatus());
        verify(repository).updateAuthorizedToExpired(expired);
    }

    @Test
    @DisplayName("并发 UK 冲突后重读同参记录并复用原授权")
    void duplicateKeyReloadsExistingRequest() {
        PrivatePackageObject existing = privatePackage(Instant.now());
        when(repository.findByRequest(CALLER, PrivatePackageBusinessType.MDM_VEHICLE_BODY_PACKAGE, "package-1"))
                .thenReturn(Optional.empty(), Optional.of(existing));
        when(repository.insert(any(PrivatePackageObject.class))).thenThrow(new DuplicateKeyException("uk_pp_request"));
        PrivatePackageUploadResult result = appService.generate(validCmd(), CALLER);
        assertEquals(existing.getObjectId(), result.getObjectId());
        assertEquals(existing.getExpiresAt(), result.getExpiresAt());
    }

    @Test
    @DisplayName("非白名单业务类型返回 OSS-811037；非 zip 返回 OSS-811040；超限返回 OSS-811038")
    void rejectsInvalidDeclaration() {
        GeneratePrivatePackageUploadCmd businessType = validCmd();
        businessType.setBusinessType("OTA_UPGRADE_LOG");
        assertEquals(OssErrorCode.PRIVATE_PACKAGE_BUSINESS_TYPE_INVALID,
                assertThrows(OssException.class, () -> appService.generate(businessType, CALLER)).getErrorCode());

        GeneratePrivatePackageUploadCmd contentType = validCmd();
        contentType.setContentType("application/gzip");
        assertEquals(OssErrorCode.PRIVATE_PACKAGE_UNSUPPORTED_CONTENT_TYPE,
                assertThrows(OssException.class, () -> appService.generate(contentType, CALLER)).getErrorCode());

        GeneratePrivatePackageUploadCmd size = validCmd();
        size.setSizeBytes(536870913L);
        assertEquals(OssErrorCode.PRIVATE_PACKAGE_INVALID_DECLARED_SIZE,
                assertThrows(OssException.class, () -> appService.generate(size, CALLER)).getErrorCode());

        GeneratePrivatePackageUploadCmd ttl = validCmd();
        ttl.setTtlSeconds(3601);
        assertEquals(OssErrorCode.PRIVATE_PACKAGE_INVALID_TTL,
                assertThrows(OssException.class, () -> appService.generate(ttl, CALLER)).getErrorCode());

        GeneratePrivatePackageUploadCmd digest = validCmd();
        digest.setSha256Hex("a".repeat(63));
        assertEquals(OssErrorCode.PRIVATE_PACKAGE_INVALID_SHA256,
                assertThrows(OssException.class, () -> appService.generate(digest, CALLER)).getErrorCode());

        verify(repository, never()).insert(any(PrivatePackageObject.class));
    }

    // ==================== complete ====================

    @Test
    @DisplayName("HEAD 全部一致才置为 UPLOADED，并保存实际值")
    void completeUploadedWhenAllMetadataMatches() {
        PrivatePackageObject privatePackage = privatePackage(Instant.now());
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(privatePackage));
        when(repository.recordCompleteReceived(any(PrivatePackageObject.class))).thenReturn(true);
        when(repository.updateAuthorizedToUploaded(privatePackage)).thenReturn(true);
        when(gateway.headObjectWithMetadata(BUCKET, OBJECT_KEY)).thenReturn(
                metadata(1024L, "application/zip", SHA256));
        PrivatePackageResult result = appService.complete(completeCmd(CALLER));
        assertEquals(PrivatePackageStatus.UPLOADED.name(), result.getStatus());
        assertEquals(1024L, result.getActualSizeBytes());
        assertEquals(SHA256, result.getActualSha256Hex());
        assertNotNull(result.getUploadedAt());
        assertNotNull(result.getReceivedAt());
        verify(gateway).headObjectWithMetadata(BUCKET, OBJECT_KEY);
    }

    @Test
    @DisplayName("物理对象不存在：置 FAILED 并返回 OSS-811046")
    void completeObjectMissing() {
        PrivatePackageObject privatePackage = privatePackage(Instant.now());
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(privatePackage));
        when(repository.updateAuthorizedToFailed(privatePackage)).thenReturn(true);
        when(gateway.headObjectWithMetadata(BUCKET, OBJECT_KEY)).thenReturn(null);
        OssException exception = assertThrows(OssException.class, () -> appService.complete(completeCmd(CALLER)));
        assertEquals(OssErrorCode.PRIVATE_PACKAGE_OBJECT_MISSING, exception.getErrorCode());
        assertEquals(PrivatePackageStatus.FAILED, privatePackage.getStatus());
        assertEquals(PrivatePackageFailureReason.OBJECT_NOT_FOUND, privatePackage.getFailureReason());
    }

    @Test
    @DisplayName("大小不符：置 FAILED、保存观察值并返回 OSS-811047")
    void completeSizeMismatch() {
        PrivatePackageObject privatePackage = privatePackage(Instant.now());
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(privatePackage));
        when(repository.updateAuthorizedToFailed(privatePackage)).thenReturn(true);
        when(gateway.headObjectWithMetadata(BUCKET, OBJECT_KEY)).thenReturn(
                metadata(2048L, "application/zip", SHA256));
        OssException exception = assertThrows(OssException.class, () -> appService.complete(completeCmd(CALLER)));
        assertEquals(OssErrorCode.PRIVATE_PACKAGE_SIZE_MISMATCH, exception.getErrorCode());
        assertEquals(PrivatePackageFailureReason.SIZE_MISMATCH, privatePackage.getFailureReason());
        assertEquals(2048L, privatePackage.getActualSize());
    }

    @Test
    @DisplayName("Content-Type 不符：置 FAILED 并返回 OSS-811048")
    void completeContentTypeMismatch() {
        PrivatePackageObject privatePackage = privatePackage(Instant.now());
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(privatePackage));
        when(repository.updateAuthorizedToFailed(privatePackage)).thenReturn(true);
        when(gateway.headObjectWithMetadata(BUCKET, OBJECT_KEY)).thenReturn(
                metadata(1024L, "application/octet-stream", SHA256));
        OssException exception = assertThrows(OssException.class, () -> appService.complete(completeCmd(CALLER)));
        assertEquals(OssErrorCode.PRIVATE_PACKAGE_CONTENT_TYPE_MISMATCH, exception.getErrorCode());
        assertEquals(PrivatePackageFailureReason.CONTENT_TYPE_MISMATCH, privatePackage.getFailureReason());
    }

    @Test
    @DisplayName("摘要元数据缺失或不符：置 FAILED 并返回 OSS-811049")
    void completeDigestMismatch() {
        PrivatePackageObject privatePackage = privatePackage(Instant.now());
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(privatePackage));
        when(repository.updateAuthorizedToFailed(privatePackage)).thenReturn(true);
        when(gateway.headObjectWithMetadata(BUCKET, OBJECT_KEY)).thenReturn(
                metadata(1024L, "application/zip", null));
        OssException exception = assertThrows(OssException.class, () -> appService.complete(completeCmd(CALLER)));
        assertEquals(OssErrorCode.PRIVATE_PACKAGE_DIGEST_MISMATCH, exception.getErrorCode());
        assertEquals(PrivatePackageFailureReason.DIGEST_MISMATCH, privatePackage.getFailureReason());
    }

    @Test
    @DisplayName("HEAD 临时故障返回 OSS-811017，不置 UPLOADED/FAILED，可用原 objectId 重试")
    void completeStorageFailureKeepsNonTerminalState() {
        PrivatePackageObject privatePackage = privatePackage(Instant.now());
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(privatePackage));
        when(gateway.headObjectWithMetadata(BUCKET, OBJECT_KEY))
                .thenThrow(new OssException(OssErrorCode.STORAGE_ERROR, "timeout"));
        OssException exception = assertThrows(OssException.class, () -> appService.complete(completeCmd(CALLER)));
        assertEquals(OssErrorCode.STORAGE_ERROR, exception.getErrorCode());
        assertEquals(PrivatePackageStatus.AUTHORIZED, privatePackage.getStatus());
        verify(repository, never()).updateAuthorizedToUploaded(any(PrivatePackageObject.class));
        verify(repository, never()).updateAuthorizedToFailed(any(PrivatePackageObject.class));
    }

    @Test
    @DisplayName("已 UPLOADED 重复 complete 幂等返回，不再 HEAD")
    void completeUploadedIsIdempotent() {
        PrivatePackageObject privatePackage = privatePackage(Instant.now());
        privatePackage.markUploaded(1024L, SHA256, "\"etag\"", "application/zip", Instant.now());
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(privatePackage));
        PrivatePackageResult result = appService.complete(completeCmd(CALLER));
        assertEquals(PrivatePackageStatus.UPLOADED.name(), result.getStatus());
        verify(gateway, never()).headObjectWithMetadata(anyString(), anyString());
    }

    @Test
    @DisplayName("已 FAILED 重复 complete 返回原确定性失败码，不再 HEAD")
    void completeFailedIsIdempotent() {
        PrivatePackageObject privatePackage = privatePackage(Instant.now());
        privatePackage.markFailed(PrivatePackageFailureReason.SIZE_MISMATCH, 2048L, SHA256, null, Instant.now());
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(privatePackage));
        OssException exception = assertThrows(OssException.class, () -> appService.complete(completeCmd(CALLER)));
        assertEquals(OssErrorCode.PRIVATE_PACKAGE_SIZE_MISMATCH, exception.getErrorCode());
        verify(gateway, never()).headObjectWithMetadata(anyString(), anyString());
    }

    @Test
    @DisplayName("已过期 AUTHORIZED 收到 complete：不 HEAD，转 EXPIRED 并返回 OSS-811045")
    void completeExpiredAuthorization() {
        PrivatePackageObject privatePackage = privatePackage(Instant.now().minusSeconds(1000));
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(privatePackage));
        when(repository.updateAuthorizedToExpired(privatePackage)).thenReturn(true);
        OssException exception = assertThrows(OssException.class, () -> appService.complete(completeCmd(CALLER)));
        assertEquals(OssErrorCode.PRIVATE_PACKAGE_STATE_CONFLICT, exception.getErrorCode());
        assertEquals(PrivatePackageStatus.EXPIRED, privatePackage.getStatus());
        verify(gateway, never()).headObjectWithMetadata(anyString(), anyString());
    }

    @Test
    @DisplayName("complete 跨调用方返回 OSS-811043，且不 HEAD")
    void completeRejectsOtherCaller() {
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(privatePackage(Instant.now())));
        OssException exception = assertThrows(OssException.class, () -> appService.complete(completeCmd(OTHER_CALLER)));
        assertEquals(OssErrorCode.PRIVATE_PACKAGE_NOT_OWNER, exception.getErrorCode());
        verifyNoInteractions(gateway);
    }

    @Test
    @DisplayName("记录不存在返回 OSS-811042")
    void completeMissingRegistration() {
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.empty());
        OssException exception = assertThrows(OssException.class, () -> appService.complete(completeCmd(CALLER)));
        assertEquals(OssErrorCode.PRIVATE_PACKAGE_NOT_FOUND, exception.getErrorCode());
        verifyNoInteractions(gateway);
    }

    @Test
    @DisplayName("complete 条件更新失败时重读，已 UPLOADED 幂等返回")
    void completeResolvesConcurrentUpdate() {
        PrivatePackageObject privatePackage = privatePackage(Instant.now());
        PrivatePackageObject uploaded = privatePackage(Instant.now());
        uploaded.markUploaded(1024L, SHA256, "\"etag\"", "application/zip", Instant.now());
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(privatePackage), Optional.of(uploaded));
        when(repository.updateAuthorizedToUploaded(privatePackage)).thenReturn(false);
        when(gateway.headObjectWithMetadata(BUCKET, OBJECT_KEY)).thenReturn(
                metadata(1024L, "application/zip", SHA256));
        PrivatePackageResult result = appService.complete(completeCmd(CALLER));
        assertEquals(PrivatePackageStatus.UPLOADED.name(), result.getStatus());
    }

    // ==================== 查询 / 下载 / 管理 ====================

    @Test
    @DisplayName("详情：过期的 AUTHORIZED 惰性转 EXPIRED")
    void detailLazyExpires() {
        PrivatePackageObject privatePackage = privatePackage(Instant.now().minusSeconds(1000));
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(privatePackage));
        when(repository.updateAuthorizedToExpired(privatePackage)).thenReturn(true);
        PrivatePackageResult result = appService.detail(OBJECT_ID, CALLER);
        assertEquals(PrivatePackageStatus.EXPIRED.name(), result.getStatus());
        verify(repository).updateAuthorizedToExpired(privatePackage);
    }

    @Test
    @DisplayName("下载地址：仅本人 UPLOADED 可签发短期 GET")
    void downloadUrlOnlyForUploadedOwner() {
        PrivatePackageObject uploaded = privatePackage(Instant.now());
        uploaded.markUploaded(1024L, SHA256, "\"etag\"", "application/zip", Instant.now());
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(uploaded));
        when(gateway.generateDownloadUrl(eq(BUCKET), eq(OBJECT_KEY), any())).thenReturn("https://signed/get");
        PrivatePackageDownloadUrlResult result = appService.downloadUrl(OBJECT_ID, CALLER);
        assertEquals("https://signed/get", result.getDownloadUrl());
        long ttl = Duration.between(Instant.now(), result.getExpiresAt()).getSeconds();
        assertTrue(ttl >= 295 && ttl <= 300);

        PrivatePackageObject pending = privatePackage(Instant.now());
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(pending));
        assertEquals(OssErrorCode.PRIVATE_PACKAGE_STATE_CONFLICT,
                assertThrows(OssException.class, () -> appService.downloadUrl(OBJECT_ID, CALLER)).getErrorCode());
    }

    @Test
    @DisplayName("Service 搜索强制注入调用方且禁止客户端覆盖")
    void searchInjectsCaller() {
        when(repository.search(any(PrivatePackageSearchCriteria.class))).thenReturn(List.of(privatePackage(Instant.now())));
        appService.search(PrivatePackageQuery.builder().callerService(CALLER).status("AUTHORIZED").build());
        ArgumentCaptor<PrivatePackageSearchCriteria> captor =
                ArgumentCaptor.forClass(PrivatePackageSearchCriteria.class);
        verify(repository).search(captor.capture());
        assertEquals(CALLER, captor.getValue().getCallerService());
        assertEquals(PrivatePackageStatus.AUTHORIZED, captor.getValue().getStatus());
        assertEquals(false, captor.getValue().isExcludeDeleted());
    }

    @Test
    @DisplayName("Service 搜索时间范围非法返回 OSS-811001")
    void searchRejectsInvalidTimeRange() {
        assertThrows(OssException.class, () -> appService.search(PrivatePackageQuery.builder()
                .callerService(CALLER)
                .beginTime(Instant.parse("2026-12-03T00:00:00Z"))
                .endTime(Instant.parse("2026-12-03T00:00:00Z"))
                .build()));
    }

    @Test
    @DisplayName("MPT 搜索缺省排除 DELETED，显式查询 DELETED 时不排除")
    void managementSearchExcludesDeletedByDefault() {
        when(repository.search(any(PrivatePackageSearchCriteria.class))).thenReturn(List.of());
        appService.managementSearch(PrivatePackageQuery.builder().build());
        ArgumentCaptor<PrivatePackageSearchCriteria> captor =
                ArgumentCaptor.forClass(PrivatePackageSearchCriteria.class);
        verify(repository).search(captor.capture());
        assertNull(captor.getValue().getCallerService());
        assertTrue(captor.getValue().isExcludeDeleted());

        appService.managementSearch(PrivatePackageQuery.builder().status("DELETED").build());
        verify(repository, org.mockito.Mockito.times(2)).search(captor.capture());
        assertEquals(false, captor.getValue().isExcludeDeleted());
    }

    @Test
    @DisplayName("删除 AUTHORIZED：先删 COS 再条件更新 DELETED")
    void deleteAuthorizedDeletesObjectThenUpdates() {
        PrivatePackageObject privatePackage = privatePackage(Instant.now());
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(privatePackage));
        when(repository.updateAuthorizedToDeleted(privatePackage)).thenReturn(true);
        appService.delete(OBJECT_ID, "1001");
        verify(gateway).deleteObject(BUCKET, OBJECT_KEY);
        verify(repository).updateAuthorizedToDeleted(privatePackage);
        verify(repository, never()).updateUploadedToDeleted(any(PrivatePackageObject.class));
        assertEquals(PrivatePackageStatus.DELETED, privatePackage.getStatus());
        assertEquals("1001", privatePackage.getDeleteBy());
    }

    @Test
    @DisplayName("删除 UPLOADED：先删 COS 再条件更新 DELETED")
    void deleteUploadedDeletesObjectThenUpdates() {
        PrivatePackageObject uploaded = privatePackage(Instant.now());
        uploaded.markUploaded(1024L, SHA256, "\"etag\"", "application/zip", Instant.now());
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(uploaded));
        when(repository.updateUploadedToDeleted(uploaded)).thenReturn(true);
        appService.delete(OBJECT_ID, "1001");
        verify(gateway).deleteObject(BUCKET, OBJECT_KEY);
        verify(repository).updateUploadedToDeleted(uploaded);
        verify(repository, never()).updateAuthorizedToDeleted(any(PrivatePackageObject.class));
    }

    @Test
    @DisplayName("删除 DELETED 幂等成功；删除 FAILED/EXPIRED 返回 OSS-811045 且不删 COS")
    void deleteIdempotentAndRejectsTerminalStates() {
        PrivatePackageObject deleted = privatePackage(Instant.now());
        deleted.markDeleted("1000", Instant.now());
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(deleted));
        appService.delete(OBJECT_ID, "1001");
        verifyNoInteractions(gateway);
        verify(repository, never()).updateAuthorizedToDeleted(any(PrivatePackageObject.class));

        PrivatePackageObject failed = privatePackage(Instant.now());
        failed.markFailed(PrivatePackageFailureReason.OBJECT_NOT_FOUND, null, null, null, Instant.now());
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(failed));
        assertEquals(OssErrorCode.PRIVATE_PACKAGE_STATE_CONFLICT,
                assertThrows(OssException.class, () -> appService.delete(OBJECT_ID, "1001")).getErrorCode());
        verifyNoInteractions(gateway);
    }

    @Test
    @DisplayName("COS 删除失败保持原状态并传播 OSS-811017")
    void deleteKeepsStateWhenStorageFails() {
        PrivatePackageObject privatePackage = privatePackage(Instant.now());
        when(repository.findByObjectId(OBJECT_ID)).thenReturn(Optional.of(privatePackage));
        org.mockito.Mockito.doThrow(new OssException(OssErrorCode.STORAGE_ERROR, "cos down"))
                .when(gateway).deleteObject(BUCKET, OBJECT_KEY);
        OssException exception = assertThrows(OssException.class, () -> appService.delete(OBJECT_ID, "1001"));
        assertEquals(OssErrorCode.STORAGE_ERROR, exception.getErrorCode());
        assertEquals(PrivatePackageStatus.AUTHORIZED, privatePackage.getStatus());
        verify(repository, never()).updateAuthorizedToDeleted(any(PrivatePackageObject.class));
    }

    @Test
    @DisplayName("过期扫描调用仓储批处理并返回更新行数")
    void expireAuthorizedBatch() {
        when(repository.expireAuthorizedBatch(any(Instant.class), eq(500))).thenReturn(3);
        assertEquals(3, appService.expireAuthorizedBatch(Instant.now()));
    }

    private GeneratePrivatePackageUploadCmd validCmd() {
        return GeneratePrivatePackageUploadCmd.builder()
                .businessType("MDM_VEHICLE_BODY_PACKAGE")
                .requestId("package-1")
                .contentType("application/zip")
                .sizeBytes(1024L)
                .sha256Hex(SHA256)
                .ttlSeconds(900)
                .build();
    }

    private CompletePrivatePackageUploadCmd completeCmd(String callerService) {
        return CompletePrivatePackageUploadCmd.builder()
                .objectId(OBJECT_ID)
                .callerService(callerService)
                .build();
    }

    private PrivatePackageObject privatePackage(Instant authorizedAt) {
        return PrivatePackageObject.authorized(OBJECT_ID, StorageProvider.TENCENT_COS, REGION, BUCKET, CALLER,
                PrivatePackageBusinessType.MDM_VEHICLE_BODY_PACKAGE, "package-1", OBJECT_KEY, "application/zip",
                1024L, SHA256, authorizedAt.plusSeconds(900), authorizedAt);
    }

    private ObjectHeadMetadata metadata(long size, String contentType, String sha256) {
        return new ObjectHeadMetadata(contentType, size, "\"etag\"", sha256);
    }

}
