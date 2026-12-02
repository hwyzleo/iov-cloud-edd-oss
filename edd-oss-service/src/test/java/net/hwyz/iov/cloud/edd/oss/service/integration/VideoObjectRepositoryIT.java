package net.hwyz.iov.cloud.edd.oss.service.integration;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.github.pagehelper.Page;
import com.github.pagehelper.autoconfigure.PageHelperAutoConfiguration;
import com.github.pagehelper.PageHelper;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.aggregate.VideoObject;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.ImageMimeType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.ObjectAccessPermission;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.StorageProvider;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoMimeType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.VideoStatus;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.query.VideoObjectSearchCriteria;
import net.hwyz.iov.cloud.edd.oss.service.domain.repository.VideoObjectRepository;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.persistence.repository.VideoObjectRepositoryImpl;
import net.hwyz.iov.cloud.framework.mysql.config.MyBatisMetaObjectHandler;
import net.hwyz.iov.cloud.framework.mysql.config.MyBatisPlusConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 视频对象仓储真实 MySQL 集成测试（EDD-OSS-DSN-CR-004 §6、§12）。
 * <p>
 * 需要本地或 CI MySQL 提供 {@code db_oss}；执行方式：
 * <pre>
 * mvn test -Dit.mysql.password=&lt;password&gt; [-Dit.mysql.username=root] \
 *          [-Dit.mysql.host=127.0.0.1] [-Dit.mysql.db=db_oss]
 * </pre>
 * 未提供密码时显式跳过（不伪造通过）。
 *
 * @author hwyz_leo
 */
@EnabledIfSystemProperty(named = "it.mysql.password", matches = ".+")
@SpringBootTest(classes = VideoObjectRepositoryIT.TestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "spring.cloud.nacos.config.enabled=false",
                "spring.cloud.nacos.discovery.enabled=false",
                "spring.datasource.url=jdbc:mysql://${it.mysql.host:127.0.0.1}:3306/${it.mysql.db:db_oss}"
                        + "?useUnicode=true&characterEncoding=utf8&allowMultiQueries=true"
                        + "&allowPublicKeyRetrieval=true&useSSL=false&connectionTimeZone=UTC"
                        + "&forceConnectionTimeZoneToSession=true&preserveInstants=true",
                "spring.datasource.username=${it.mysql.username:root}",
                "spring.datasource.password=${it.mysql.password:}",
                "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
                "spring.flyway.enabled=true",
                "spring.flyway.locations=classpath:db/migration",
                "spring.flyway.baseline-on-migrate=true",
                "spring.flyway.baseline-version=0",
                "spring.flyway.table=flyway_schema_history",
                "spring.flyway.validate-on-migrate=true"
        })
@Transactional
class VideoObjectRepositoryIT {

    private static final String CALLER = "it-vso";
    private static final String OTHER_CALLER = "it-other";
    private static final String BUCKET = "it-public-bucket";
    private static final String REGION = "ap-shanghai";

    @Autowired
    private VideoObjectRepository videoObjectRepository;

    @Autowired
    private DataSource dataSource;

    @AfterEach
    void tearDown() {
        PageHelper.clearPage();
    }

    @Test
    @DisplayName("Flyway V4 可从 V1/V2/V3 前向执行并创建 tb_video_object")
    void flywayMigrationApplied() throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() "
                             + "AND table_name = 'tb_video_object'");
             ResultSet resultSet = statement.executeQuery()) {
            assertTrue(resultSet.next());
            assertEquals(1, resultSet.getInt(1));
        }
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '4' AND success = 1");
             ResultSet resultSet = statement.executeQuery()) {
            assertTrue(resultSet.next());
            assertEquals(1, resultSet.getInt(1));
        }
    }

    @Test
    @DisplayName("objectId、(bucketName,objectKey) 与 coverObjectKey 三个唯一约束生效")
    void uniqueConstraints() {
        videoObjectRepository.insert(newPending("dup-object", "videos/it-vso/dup-object.mp4", null));

        assertThrows(DuplicateKeyException.class, () -> videoObjectRepository.insert(
                newPending("dup-object", "videos/it-vso/dup-object-2.mp4", null)));
        assertThrows(DuplicateKeyException.class, () -> videoObjectRepository.insert(
                newPending("dup-object-2", "videos/it-vso/dup-object.mp4", null)));
        videoObjectRepository.insert(newPending("dup-object-3", "videos/it-vso/dup-object-3.mp4",
                "videos/it-vso/dup-object/cover.jpg"));
        assertThrows(DuplicateKeyException.class, () -> videoObjectRepository.insert(
                newPending("dup-object-4", "videos/it-vso/dup-object-4.mp4",
                        "videos/it-vso/dup-object/cover.jpg")));
    }

    @Test
    @DisplayName("PENDING 登记保存封面声明 MIME，但不含实际元数据")
    void insertPending() {
        videoObjectRepository.insert(newPending("insert-object", "videos/it-vso/insert-object.mp4",
                "videos/it-vso/insert-object/cover.jpg"));
        VideoObject reloaded = videoObjectRepository.findByObjectId("insert-object").orElseThrow();
        assertEquals(VideoStatus.PENDING, reloaded.getStatus());
        assertEquals(VideoMimeType.MP4, reloaded.getDeclaredContentType());
        assertEquals("model-x-ad.mp4", reloaded.getOriginalFilename());
        assertNull(reloaded.getActualContentType());
        assertNull(reloaded.getActualSize());
        assertNull(reloaded.getUploadTime());
        assertEquals(ImageMimeType.IMAGE_JPEG, reloaded.getCoverContentType());
        assertNull(reloaded.getCoverSize());
        assertNull(reloaded.getCoverEtag());
        assertTrue(reloaded.hasCover());
        assertEquals(1, reloaded.getRowVersion());
    }

    @Test
    @DisplayName("PENDING → UPLOADED 条件更新校验 row_version，旧版本更新失败")
    void conditionalUpload() {
        videoObjectRepository.insert(newPending("upload-object", "videos/it-vso/upload-object.mp4",
                "videos/it-vso/upload-object/cover.jpg"));
        VideoObject stale = videoObjectRepository.findByObjectId("upload-object").orElseThrow();

        VideoObject current = videoObjectRepository.findByObjectId("upload-object").orElseThrow();
        current.markUploaded(VideoMimeType.MP4, 314572800L, "\"etag-video\"", ImageMimeType.IMAGE_JPEG,
                204800L, "\"etag-cover\"", CALLER, Instant.now());
        assertTrue(videoObjectRepository.updatePendingToUploaded(current));

        VideoObject reloaded = videoObjectRepository.findByObjectId("upload-object").orElseThrow();
        assertEquals(VideoStatus.UPLOADED, reloaded.getStatus());
        assertEquals(314572800L, reloaded.getActualSize());
        assertEquals("\"etag-video\"", reloaded.getEtag());
        assertEquals(204800L, reloaded.getCoverSize());
        assertEquals("\"etag-cover\"", reloaded.getCoverEtag());
        assertNotNull(reloaded.getUploadTime());
        assertEquals(2, reloaded.getRowVersion());

        stale.markUploaded(VideoMimeType.MP4, 314572800L, "etag-other", ImageMimeType.IMAGE_JPEG, 204800L,
                "etag-cover-other", CALLER, Instant.now());
        assertFalse(videoObjectRepository.updatePendingToUploaded(stale));
    }

    @Test
    @DisplayName("PENDING → DELETED 与 UPLOADED → DELETED 条件更新，且不物理删除、row_valid 不变")
    void conditionalDeleteKeepsRow() throws Exception {
        videoObjectRepository.insert(newPending("delete-pending", "videos/it-vso/delete-pending.mp4", null));
        VideoObject pending = videoObjectRepository.findByObjectId("delete-pending").orElseThrow();
        pending.markDeleted("1001", Instant.now());
        assertTrue(videoObjectRepository.updatePendingToDeleted(pending));
        assertEquals(VideoStatus.DELETED,
                videoObjectRepository.findByObjectId("delete-pending").orElseThrow().getStatus());

        videoObjectRepository.insert(newPending("delete-uploaded", "videos/it-vso/delete-uploaded.mp4", null));
        VideoObject uploaded = videoObjectRepository.findByObjectId("delete-uploaded").orElseThrow();
        uploaded.markUploaded(VideoMimeType.MP4, 1024L, "\"etag\"", null, null, null, CALLER, Instant.now());
        assertTrue(videoObjectRepository.updatePendingToUploaded(uploaded));
        VideoObject stale = videoObjectRepository.findByObjectId("delete-uploaded").orElseThrow();
        VideoObject current = videoObjectRepository.findByObjectId("delete-uploaded").orElseThrow();
        current.markDeleted("1002", Instant.now());
        assertTrue(videoObjectRepository.updateUploadedToDeleted(current));
        assertEquals(VideoStatus.DELETED,
                videoObjectRepository.findByObjectId("delete-uploaded").orElseThrow().getStatus());

        stale.markDeleted("1001", Instant.now());
        assertFalse(videoObjectRepository.updateUploadedToDeleted(stale));

        Connection connection = DataSourceUtils.getConnection(dataSource);
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*), MIN(row_valid) FROM tb_video_object "
                        + "WHERE object_id IN ('delete-pending', 'delete-uploaded')");
             ResultSet resultSet = statement.executeQuery()) {
            assertTrue(resultSet.next());
            assertEquals(2, resultSet.getInt(1));
            assertEquals(1, resultSet.getInt(2));
        } finally {
            DataSourceUtils.releaseConnection(connection, dataSource);
        }
    }

    @Test
    @DisplayName("分页查询缺省排除 DELETED，支持过滤并固定 id DESC")
    void searchDefaultAndFilters() {
        Instant now = Instant.now();
        videoObjectRepository.insert(newPending("search-1", "videos/it-vso/search-1.mp4", null));
        videoObjectRepository.insert(newPending("search-2", "videos/it-vso/search-2.webm", null,
                VideoMimeType.WEBM, "model-b.webm"));
        VideoObject uploaded = videoObjectRepository.findByObjectId("search-2").orElseThrow();
        uploaded.markUploaded(VideoMimeType.WEBM, 2048L, "\"etag\"", null, null, null, CALLER, now);
        assertTrue(videoObjectRepository.updatePendingToUploaded(uploaded));

        videoObjectRepository.insert(newPending("search-3", "videos/it-vso/search-3.mp4", null));
        VideoObject deleted = videoObjectRepository.findByObjectId("search-3").orElseThrow();
        deleted.markDeleted("1001", now);
        assertTrue(videoObjectRepository.updatePendingToDeleted(deleted));

        videoObjectRepository.insert(VideoObject.pending("search-other", StorageProvider.TENCENT_COS, REGION,
                BUCKET, "videos/it-other/search-other.mp4", OTHER_CALLER, "other.mp4", VideoMimeType.MP4,
                1024L, ObjectAccessPermission.PUBLIC_READ_PRIVATE_WRITE, now.plusSeconds(900), null, null,
                OTHER_CALLER, now));

        PageHelper.startPage(1, 10);
        List<VideoObject> results = videoObjectRepository.search(VideoObjectSearchCriteria.builder()
                .serviceName(CALLER)
                .build());
        assertEquals(2, results.size());
        assertTrue(results instanceof Page<?>);
        assertEquals(2, ((Page<?>) results).getTotal());
        assertEquals("search-2", results.get(0).getObjectId());
        assertEquals("search-1", results.get(1).getObjectId());
        assertFalse(results.stream().anyMatch(item -> OTHER_CALLER.equals(item.getServiceName())));

        PageHelper.startPage(1, 10);
        List<VideoObject> deletedResults = videoObjectRepository.search(VideoObjectSearchCriteria.builder()
                .serviceName(CALLER)
                .status(VideoStatus.DELETED)
                .build());
        assertEquals(1, deletedResults.size());
        assertEquals("search-3", deletedResults.get(0).getObjectId());

        PageHelper.startPage(1, 10);
        List<VideoObject> webmResults = videoObjectRepository.search(VideoObjectSearchCriteria.builder()
                .serviceName(CALLER)
                .contentType("video/webm")
                .build());
        assertEquals(1, webmResults.size());
        assertEquals("search-2", webmResults.get(0).getObjectId());

        PageHelper.startPage(1, 10);
        List<VideoObject> prefixResults = videoObjectRepository.search(VideoObjectSearchCriteria.builder()
                .serviceName(CALLER)
                .originalFilenamePrefix("model-")
                .build());
        assertEquals(2, prefixResults.size());

        PageHelper.startPage(1, 10);
        List<VideoObject> uploadTimeResults = videoObjectRepository.search(VideoObjectSearchCriteria.builder()
                .serviceName(CALLER)
                .uploadBeginTime(now.minusSeconds(60))
                .uploadEndTime(now.plusSeconds(60))
                .build());
        assertEquals(1, uploadTimeResults.size());
        assertEquals("search-2", uploadTimeResults.get(0).getObjectId());

        PageHelper.startPage(1, 1);
        List<VideoObject> firstPage = videoObjectRepository.search(VideoObjectSearchCriteria.builder()
                .serviceName(CALLER)
                .build());
        assertEquals(1, firstPage.size());
        assertEquals("search-2", firstPage.get(0).getObjectId());
        PageHelper.startPage(2, 1);
        List<VideoObject> secondPage = videoObjectRepository.search(VideoObjectSearchCriteria.builder()
                .serviceName(CALLER)
                .build());
        assertEquals(1, secondPage.size());
        assertEquals("search-1", secondPage.get(0).getObjectId());
    }

    private static VideoObject newPending(String objectId, String objectKey, String coverObjectKey) {
        return newPending(objectId, objectKey, coverObjectKey, VideoMimeType.MP4, "model-x-ad.mp4");
    }

    private static VideoObject newPending(String objectId, String objectKey, String coverObjectKey,
                                          VideoMimeType contentType, String originalFilename) {
        return VideoObject.pending(objectId, StorageProvider.TENCENT_COS, REGION, BUCKET, objectKey, CALLER,
                originalFilename, contentType, 314572800L, ObjectAccessPermission.PUBLIC_READ_PRIVATE_WRITE,
                Instant.now().plusSeconds(900), coverObjectKey,
                coverObjectKey == null ? null : ImageMimeType.IMAGE_JPEG, CALLER, Instant.now());
    }

    @SpringBootConfiguration
    @ImportAutoConfiguration({DataSourceAutoConfiguration.class, DataSourceTransactionManagerAutoConfiguration.class,
            TransactionAutoConfiguration.class, FlywayAutoConfiguration.class, MyBatisPlusConfig.class,
            MybatisPlusAutoConfiguration.class, PageHelperAutoConfiguration.class})
    @MapperScan("net.hwyz.iov.cloud.edd.oss.service.infrastructure.persistence.mapper")
    @ComponentScan(basePackageClasses = VideoObjectRepositoryImpl.class)
    @Import(MyBatisMetaObjectHandler.class)
    static class TestApplication {
    }

}
