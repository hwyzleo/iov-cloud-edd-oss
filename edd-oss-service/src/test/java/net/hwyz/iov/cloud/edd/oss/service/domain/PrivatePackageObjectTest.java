package net.hwyz.iov.cloud.edd.oss.service.domain;

import net.hwyz.iov.cloud.edd.oss.service.domain.model.aggregate.PrivatePackageObject;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageBusinessType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageFailureReason;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageStatus;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.StorageProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 私有资源包聚合单元测试（EDD-OSS-DSN-CR-005 §4.1、§4.2）。
 *
 * @author hwyz_leo
 */
class PrivatePackageObjectTest {

    private static final String SHA256 = "a".repeat(64);
    private static final Instant AUTHORIZED_AT = Instant.parse("2026-12-03T10:00:00Z");
    private static final Instant EXPIRES_AT = AUTHORIZED_AT.plusSeconds(900);

    @Test
    @DisplayName("授权登记初始为 AUTHORIZED，且不包含上传成功事实")
    void authorizedInitialState() {
        PrivatePackageObject privatePackage = authorized();
        assertEquals(PrivatePackageStatus.AUTHORIZED, privatePackage.getStatus());
        assertNull(privatePackage.getUploadedAt());
        assertNull(privatePackage.getActualSize());
        assertNull(privatePackage.getActualSha256());
        assertNull(privatePackage.getEtag());
        assertNull(privatePackage.getReceivedAt());
        assertNull(privatePackage.getDeleteTime());
        assertEquals(1, privatePackage.getRowVersion());
        assertTrue(privatePackage.belongsTo("edd-mdm"));
        assertFalse(privatePackage.belongsTo("edd-other"));
    }

    @Test
    @DisplayName("receivedAt 仅首次写入，后续 complete 不覆盖")
    void receivedAtOnlyWrittenOnce() {
        PrivatePackageObject privatePackage = authorized();
        Instant first = AUTHORIZED_AT.plusSeconds(10);
        Instant second = AUTHORIZED_AT.plusSeconds(20);
        assertTrue(privatePackage.recordCompleteReceived(first));
        assertEquals(first, privatePackage.getReceivedAt());
        assertFalse(privatePackage.recordCompleteReceived(second));
        assertEquals(first, privatePackage.getReceivedAt());
    }

    @Test
    @DisplayName("HEAD 全部一致才可置为 UPLOADED，并保存实际元数据")
    void markUploadedWhenMetadataMatches() {
        PrivatePackageObject privatePackage = authorized();
        privatePackage.recordCompleteReceived(AUTHORIZED_AT.plusSeconds(10));
        privatePackage.markUploaded(1024L, SHA256, "\"etag\"", "application/zip",
                AUTHORIZED_AT.plusSeconds(20));
        assertEquals(PrivatePackageStatus.UPLOADED, privatePackage.getStatus());
        assertEquals(1024L, privatePackage.getActualSize());
        assertEquals(SHA256, privatePackage.getActualSha256());
        assertEquals("\"etag\"", privatePackage.getEtag());
        assertEquals(AUTHORIZED_AT.plusSeconds(20), privatePackage.getUploadedAt());
        assertEquals(AUTHORIZED_AT.plusSeconds(10), privatePackage.getReceivedAt());
        assertTrue(privatePackage.isUploaded());
    }

    @Test
    @DisplayName("大小、摘要、Content-Type、ETag 任一不符都不得置为 UPLOADED")
    void markUploadedRejectsMismatch() {
        PrivatePackageObject sizeMismatch = authorized();
        assertThrows(IllegalStateException.class, () -> sizeMismatch.markUploaded(1025L, SHA256, "etag",
                "application/zip", AUTHORIZED_AT.plusSeconds(10)));

        PrivatePackageObject digestMismatch = authorized();
        assertThrows(IllegalStateException.class, () -> digestMismatch.markUploaded(1024L, "b".repeat(64), "etag",
                "application/zip", AUTHORIZED_AT.plusSeconds(10)));

        PrivatePackageObject digestMissing = authorized();
        assertThrows(IllegalStateException.class, () -> digestMissing.markUploaded(1024L, null, "etag",
                "application/zip", AUTHORIZED_AT.plusSeconds(10)));

        PrivatePackageObject contentTypeMismatch = authorized();
        assertThrows(IllegalStateException.class, () -> contentTypeMismatch.markUploaded(1024L, SHA256, "etag",
                "application/octet-stream", AUTHORIZED_AT.plusSeconds(10)));

        PrivatePackageObject etagMissing = authorized();
        assertThrows(IllegalStateException.class, () -> etagMissing.markUploaded(1024L, SHA256, null,
                "application/zip", AUTHORIZED_AT.plusSeconds(10)));

        assertEquals(PrivatePackageStatus.AUTHORIZED, sizeMismatch.getStatus());
        assertEquals(PrivatePackageStatus.AUTHORIZED, digestMismatch.getStatus());
        assertEquals(PrivatePackageStatus.AUTHORIZED, digestMissing.getStatus());
        assertEquals(PrivatePackageStatus.AUTHORIZED, contentTypeMismatch.getStatus());
        assertEquals(PrivatePackageStatus.AUTHORIZED, etagMissing.getStatus());
    }

    @Test
    @DisplayName("过期 AUTHORIZED 不允许置为 UPLOADED")
    void markUploadedRejectsExpiredAuthorization() {
        PrivatePackageObject privatePackage = authorized();
        assertThrows(IllegalStateException.class, () -> privatePackage.markUploaded(1024L, SHA256, "etag",
                "application/zip", EXPIRES_AT));
    }

    @Test
    @DisplayName("确定性失败保存观察元数据与原因码，且为终态")
    void markFailedStoresObservedMetadata() {
        PrivatePackageObject privatePackage = authorized();
        privatePackage.recordCompleteReceived(AUTHORIZED_AT.plusSeconds(10));
        privatePackage.markFailed(PrivatePackageFailureReason.SIZE_MISMATCH, 2048L, "c".repeat(64), "\"etag\"",
                AUTHORIZED_AT.plusSeconds(20));
        assertEquals(PrivatePackageStatus.FAILED, privatePackage.getStatus());
        assertEquals(PrivatePackageFailureReason.SIZE_MISMATCH, privatePackage.getFailureReason());
        assertEquals(2048L, privatePackage.getActualSize());
        assertEquals("c".repeat(64), privatePackage.getActualSha256());
        assertEquals("\"etag\"", privatePackage.getEtag());
        assertNull(privatePackage.getUploadedAt());
        assertThrows(IllegalStateException.class, () -> privatePackage.markUploaded(2048L, "c".repeat(64), "etag",
                "application/zip", AUTHORIZED_AT.plusSeconds(30)));
        assertThrows(IllegalStateException.class, () -> privatePackage.markDeleted("1001",
                AUTHORIZED_AT.plusSeconds(30)));
    }

    @Test
    @DisplayName("仅到期 AUTHORIZED 可转 EXPIRED，且不改写 uploadedAt")
    void markExpiredOnlyWhenExpired() {
        PrivatePackageObject privatePackage = authorized();
        assertThrows(IllegalStateException.class, () -> privatePackage.markExpired(AUTHORIZED_AT.plusSeconds(1)));
        privatePackage.markExpired(EXPIRES_AT);
        assertEquals(PrivatePackageStatus.EXPIRED, privatePackage.getStatus());
        assertNull(privatePackage.getUploadedAt());
        assertTrue(privatePackage.isExpired());
        assertThrows(IllegalStateException.class, () -> privatePackage.markUploaded(1024L, SHA256, "etag",
                "application/zip", EXPIRES_AT.plusSeconds(1)));
        assertThrows(IllegalStateException.class, () -> privatePackage.markDeleted("1001",
                EXPIRES_AT.plusSeconds(1)));
    }

    @Test
    @DisplayName("删除仅允许 AUTHORIZED/UPLOADED → DELETED，保留元数据并记录操作人")
    void markDeletedFromAuthorizedAndUploaded() {
        PrivatePackageObject authorized = authorized();
        authorized.markDeleted("1001", AUTHORIZED_AT.plusSeconds(30));
        assertEquals(PrivatePackageStatus.DELETED, authorized.getStatus());
        assertEquals("1001", authorized.getDeleteBy());
        assertNotNull(authorized.getDeleteTime());
        assertNull(authorized.getUploadedAt());

        PrivatePackageObject uploaded = authorized();
        uploaded.markUploaded(1024L, SHA256, "etag", "application/zip", AUTHORIZED_AT.plusSeconds(10));
        uploaded.markDeleted("1002", AUTHORIZED_AT.plusSeconds(30));
        assertEquals(PrivatePackageStatus.DELETED, uploaded.getStatus());
        assertEquals("1002", uploaded.getDeleteBy());
        assertEquals(1024L, uploaded.getActualSize());
        assertEquals(SHA256, uploaded.getDeclaredSha256());
    }

    @Test
    @DisplayName("UPLOADED 到达原授权过期时间后仍保持 UPLOADED")
    void uploadedSurvivesOriginalExpiration() {
        PrivatePackageObject privatePackage = authorized();
        privatePackage.markUploaded(1024L, SHA256, "etag", "application/zip", AUTHORIZED_AT.plusSeconds(10));
        assertFalse(privatePackage.isUploadExpired(EXPIRES_AT.plusSeconds(1)));
        assertEquals(PrivatePackageStatus.UPLOADED, privatePackage.getStatus());
    }

    @Test
    @DisplayName("过期判定边界为 now >= expiresAt")
    void expirationBoundary() {
        PrivatePackageObject privatePackage = authorized();
        assertFalse(privatePackage.isUploadExpired(EXPIRES_AT.minusMillis(1)));
        assertTrue(privatePackage.isUploadExpired(EXPIRES_AT));
    }

    @Test
    @DisplayName("条件更新成功后乐观锁版本递增")
    void increaseRowVersion() {
        PrivatePackageObject privatePackage = authorized();
        privatePackage.increaseRowVersion("edd-mdm", AUTHORIZED_AT.plusSeconds(5));
        assertEquals(2, privatePackage.getRowVersion());
    }

    private PrivatePackageObject authorized() {
        return PrivatePackageObject.authorized("2d27a68e-2ee6-4a0e-a15f-fca2a451a7a3",
                StorageProvider.TENCENT_COS, "ap-guangzhou", "private-package-bucket", "edd-mdm",
                PrivatePackageBusinessType.MDM_VEHICLE_BODY_PACKAGE, "package-1",
                "packages/edd-mdm/MDM_VEHICLE_BODY_PACKAGE/20261203/2d27a68e-2ee6-4a0e-a15f-fca2a451a7a3",
                "application/zip", 1024L, SHA256, EXPIRES_AT, AUTHORIZED_AT);
    }

}
