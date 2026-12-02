package net.hwyz.iov.cloud.edd.oss.service.domain;

import net.hwyz.iov.cloud.edd.oss.service.domain.model.aggregate.VideoObject;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.ImageMimeType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.ObjectAccessPermission;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.StorageProvider;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoMimeType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 视频对象聚合单元测试（EDD-OSS-DSN-CR-004 §4.1、§4.2）。
 *
 * @author hwyz_leo
 */
class VideoObjectTest {

    private static final String OBJECT_ID = "2d27a68e-2ee6-4a0e-a15f-fca2a451a7a3";
    private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");
    private static final Instant EXPIRE_AT = NOW.plusSeconds(900);

    @Test
    @DisplayName("PENDING 初始登记不含实际元数据，且封面声明 MIME 已落库")
    void pendingInitialState() {
        VideoObject videoObject = pendingWithCover();
        assertEquals(VideoStatus.PENDING, videoObject.getStatus());
        assertNull(videoObject.getActualContentType());
        assertNull(videoObject.getActualSize());
        assertNull(videoObject.getEtag());
        assertNull(videoObject.getUploadTime());
        assertNull(videoObject.getCoverSize());
        assertNull(videoObject.getCoverEtag());
        assertEquals(ImageMimeType.IMAGE_JPEG, videoObject.getCoverContentType());
        assertEquals(1, videoObject.getRowVersion());
        assertTrue(videoObject.hasCover());
        assertTrue(videoObject.belongsTo("otd-vso"));
        assertFalse(videoObject.belongsTo("edd-oss"));
    }

    @Test
    @DisplayName("无封面视频 HEAD 一致可置为 UPLOADED")
    void markUploadedWithoutCover() {
        VideoObject videoObject = pendingWithoutCover();
        videoObject.markUploaded(VideoMimeType.MP4, 314572800L, "\"etag-video\"", null, null, null,
                "otd-vso", NOW.plusSeconds(30));
        assertEquals(VideoStatus.UPLOADED, videoObject.getStatus());
        assertEquals(314572800L, videoObject.getActualSize());
        assertEquals("\"etag-video\"", videoObject.getEtag());
        assertEquals(NOW.plusSeconds(30), videoObject.getUploadTime());
        assertNull(videoObject.getCoverSize());
        assertTrue(videoObject.isUploaded());
        assertFalse(videoObject.isPending());
    }

    @Test
    @DisplayName("含封面视频核验一致后同时保存封面实际元数据")
    void markUploadedWithCover() {
        VideoObject videoObject = pendingWithCover();
        videoObject.markUploaded(VideoMimeType.MP4, 314572800L, "\"etag-video\"",
                ImageMimeType.IMAGE_JPEG, 204800L, "\"etag-cover\"", "otd-vso", NOW.plusSeconds(30));
        assertEquals(VideoStatus.UPLOADED, videoObject.getStatus());
        assertEquals(ImageMimeType.IMAGE_JPEG, videoObject.getCoverContentType());
        assertEquals(204800L, videoObject.getCoverSize());
        assertEquals("\"etag-cover\"", videoObject.getCoverEtag());
    }

    @Test
    @DisplayName("声明封面但缺少封面实际元数据不得置为 UPLOADED")
    void markUploadedRejectsMissingCoverMetadata() {
        VideoObject videoObject = pendingWithCover();
        assertThrows(IllegalArgumentException.class, () -> videoObject.markUploaded(VideoMimeType.MP4, 1024L,
                "etag", null, null, null, "otd-vso", NOW.plusSeconds(30)));
        assertEquals(VideoStatus.PENDING, videoObject.getStatus());
    }

    @Test
    @DisplayName("封面实际 MIME 与声明不一致不得置为 UPLOADED")
    void markUploadedRejectsCoverMimeMismatch() {
        VideoObject videoObject = pendingWithCover();
        assertThrows(IllegalArgumentException.class, () -> videoObject.markUploaded(VideoMimeType.MP4, 1024L,
                "etag", ImageMimeType.IMAGE_PNG, 204800L, "etag-cover", "otd-vso", NOW.plusSeconds(30)));
    }

    @Test
    @DisplayName("实际大小或 ETag 缺失不得置为 UPLOADED")
    void markUploadedRejectsMissingVideoMetadata() {
        VideoObject zeroSize = pendingWithoutCover();
        assertThrows(IllegalArgumentException.class, () -> zeroSize.markUploaded(VideoMimeType.MP4, 0L, "etag",
                null, null, null, "otd-vso", NOW.plusSeconds(30)));
        VideoObject noEtag = pendingWithoutCover();
        assertThrows(IllegalArgumentException.class, () -> noEtag.markUploaded(VideoMimeType.MP4, 1024L, " ",
                null, null, null, "otd-vso", NOW.plusSeconds(30)));
    }

    @Test
    @DisplayName("已过期 PENDING 不得置为 UPLOADED")
    void markUploadedRejectsExpired() {
        VideoObject videoObject = pendingWithoutCover();
        assertThrows(IllegalStateException.class, () -> videoObject.markUploaded(VideoMimeType.MP4, 1024L, "etag",
                null, null, null, "otd-vso", EXPIRE_AT));
        assertEquals(VideoStatus.PENDING, videoObject.getStatus());
    }

    @Test
    @DisplayName("过期判定仅作用于 PENDING")
    void isExpiredOnlyForPending() {
        VideoObject videoObject = pendingWithoutCover();
        assertFalse(videoObject.isExpired(EXPIRE_AT.minusMillis(1)));
        assertTrue(videoObject.isExpired(EXPIRE_AT));
        videoObject.markUploaded(VideoMimeType.MP4, 1024L, "etag", null, null, null, "otd-vso",
                NOW.plusSeconds(30));
        assertFalse(videoObject.isExpired(EXPIRE_AT.plusSeconds(3600)));
    }

    @Test
    @DisplayName("DELETED 为终态：重复删除或再次流转均被拒绝")
    void deletedIsTerminal() {
        VideoObject videoObject = pendingWithoutCover();
        videoObject.markUploaded(VideoMimeType.MP4, 1024L, "etag", null, null, null, "otd-vso",
                NOW.plusSeconds(30));
        videoObject.markDeleted("1001", NOW.plusSeconds(60));
        assertEquals(VideoStatus.DELETED, videoObject.getStatus());
        assertEquals("1001", videoObject.getDeleteBy());
        assertEquals(NOW.plusSeconds(60), videoObject.getDeleteTime());
        assertThrows(IllegalStateException.class, () -> videoObject.markDeleted("1001", NOW.plusSeconds(120)));
        assertThrows(IllegalStateException.class, () -> videoObject.markUploaded(VideoMimeType.MP4, 1024L, "etag",
                null, null, null, "otd-vso", NOW.plusSeconds(120)));
    }

    @Test
    @DisplayName("PENDING 可直接删除（BUGFIX-001 语义）")
    void pendingCanBeDeleted() {
        VideoObject videoObject = pendingWithCover();
        videoObject.markDeleted("1001", NOW.plusSeconds(60));
        assertEquals(VideoStatus.DELETED, videoObject.getStatus());
        assertTrue(videoObject.isDeleted());
    }

    @Test
    @DisplayName("条件更新成功后递增乐观锁版本")
    void increaseRowVersion() {
        VideoObject videoObject = pendingWithoutCover();
        videoObject.increaseRowVersion("1001", NOW.plusSeconds(60));
        assertEquals(2, videoObject.getRowVersion());
        assertEquals("1001", videoObject.getModifyBy());
    }

    static VideoObject pendingWithoutCover() {
        return VideoObject.pending(OBJECT_ID, StorageProvider.TENCENT_COS, "ap-shanghai", "iov-public-1253442587",
                "videos/otd-vso/" + OBJECT_ID + ".mp4", "otd-vso", "model-x-ad.mp4", VideoMimeType.MP4,
                314572800L, ObjectAccessPermission.PUBLIC_READ_PRIVATE_WRITE, EXPIRE_AT, null, null, "otd-vso", NOW);
    }

    static VideoObject pendingWithCover() {
        return VideoObject.pending(OBJECT_ID, StorageProvider.TENCENT_COS, "ap-shanghai", "iov-public-1253442587",
                "videos/otd-vso/" + OBJECT_ID + ".mp4", "otd-vso", "model-x-ad.mp4", VideoMimeType.MP4,
                314572800L, ObjectAccessPermission.PUBLIC_READ_PRIVATE_WRITE, EXPIRE_AT,
                "videos/otd-vso/" + OBJECT_ID + "/cover.jpg", ImageMimeType.IMAGE_JPEG, "otd-vso", NOW);
    }

}
