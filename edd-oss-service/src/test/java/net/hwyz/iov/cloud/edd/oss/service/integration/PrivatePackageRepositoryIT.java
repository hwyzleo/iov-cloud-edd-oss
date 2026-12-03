package net.hwyz.iov.cloud.edd.oss.service.integration;

import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.aggregate.PrivatePackageObject;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageBusinessType;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageFailureReason;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.PrivatePackageStatus;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.enums.StorageProvider;
import net.hwyz.iov.cloud.edd.oss.service.domain.model.query.PrivatePackageSearchCriteria;
import net.hwyz.iov.cloud.edd.oss.service.domain.repository.PrivatePackageRepository;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.persistence.repository.PrivatePackageRepositoryImpl;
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
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 私有资源包仓储真实 MySQL 集成测试（EDD-OSS-DSN-CR-005 §6、§12）。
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
@SpringBootTest(classes = PrivatePackageRepositoryIT.TestApplication.class,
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
class PrivatePackageRepositoryIT {

    private static final String CALLER = "edd-mdm";
    private static final String OTHER_CALLER = "edd-other";
    private static final String SHA256 = "a".repeat(64);
    private static final String BUCKET = "it-private-package-bucket";

    @Autowired
    private PrivatePackageRepository privatePackageRepository;

    @Autowired
    private DataSource dataSource;

    @AfterEach
    void tearDown() {
        PageHelper.clearPage();
    }

    @Test
    @DisplayName("Flyway V5 可从 V1～V4 前向执行并创建 tb_private_package_object")
    void flywayMigrationApplied() throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() "
                             + "AND table_name = 'tb_private_package_object'");
             ResultSet resultSet = statement.executeQuery()) {
            assertTrue(resultSet.next());
            assertEquals(1, resultSet.getInt(1));
        }
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '5' AND success = 1");
             ResultSet resultSet = statement.executeQuery()) {
            assertTrue(resultSet.next());
            assertEquals(1, resultSet.getInt(1));
        }
    }

    @Test
    @DisplayName("objectId、幂等键与 objectKey 三个唯一约束生效")
    void uniqueConstraints() {
        String objectId = UUID.randomUUID().toString();
        PrivatePackageObject first = authorized(objectId, "request-dup", key(objectId));
        privatePackageRepository.insert(first);

        assertThrows(DuplicateKeyException.class, () -> privatePackageRepository.insert(
                authorized(objectId, "request-dup-2", key(UUID.randomUUID().toString()))));
        assertThrows(DuplicateKeyException.class, () -> privatePackageRepository.insert(
                authorized(UUID.randomUUID().toString(), "request-dup", key(UUID.randomUUID().toString()))));
        assertThrows(DuplicateKeyException.class, () -> privatePackageRepository.insert(
                authorized(UUID.randomUUID().toString(), "request-dup-3", key(objectId))));
    }

    @Test
    @DisplayName("按 objectId 与 (callerService,businessType,requestId) 查询，跨调用方不可见")
    void findByObjectIdAndRequest() {
        String objectId = UUID.randomUUID().toString();
        privatePackageRepository.insert(authorized(objectId, "request-query", key(objectId)));

        assertTrue(privatePackageRepository.findByObjectId(objectId).isPresent());
        assertTrue(privatePackageRepository.findByRequest(CALLER,
                PrivatePackageBusinessType.MDM_VEHICLE_BODY_PACKAGE, "request-query").isPresent());
        assertFalse(privatePackageRepository.findByRequest(OTHER_CALLER,
                PrivatePackageBusinessType.MDM_VEHICLE_BODY_PACKAGE, "request-query").isPresent());
    }

    @Test
    @DisplayName("receivedAt 仅首次写入，不被后续 complete 覆盖")
    void receivedAtNotOverwritten() {
        String objectId = UUID.randomUUID().toString();
        privatePackageRepository.insert(authorized(objectId, "request-received", key(objectId)));

        Instant first = Instant.parse("2026-12-03T10:01:00Z");
        PrivatePackageObject privatePackage = privatePackageRepository.findByObjectId(objectId).orElseThrow();
        privatePackage.recordCompleteReceived(first);
        assertTrue(privatePackageRepository.recordCompleteReceived(privatePackage));

        PrivatePackageObject reloaded = privatePackageRepository.findByObjectId(objectId).orElseThrow();
        assertEquals(first, reloaded.getReceivedAt());

        PrivatePackageObject second = privatePackageRepository.findByObjectId(objectId).orElseThrow();
        assertFalse(second.recordCompleteReceived(Instant.parse("2026-12-03T10:02:00Z")));
        assertFalse(privatePackageRepository.recordCompleteReceived(second));
        assertEquals(first, privatePackageRepository.findByObjectId(objectId).orElseThrow().getReceivedAt());
    }

    @Test
    @DisplayName("AUTHORIZED → UPLOADED 条件更新校验 row_version，旧版本更新失败")
    void conditionalUpload() {
        String objectId = UUID.randomUUID().toString();
        privatePackageRepository.insert(authorized(objectId, "request-upload", key(objectId)));
        PrivatePackageObject stale = privatePackageRepository.findByObjectId(objectId).orElseThrow();

        PrivatePackageObject current = privatePackageRepository.findByObjectId(objectId).orElseThrow();
        current.markUploaded(1024L, SHA256, "\"etag\"", "application/zip", Instant.now());
        assertTrue(privatePackageRepository.updateAuthorizedToUploaded(current));

        PrivatePackageObject reloaded = privatePackageRepository.findByObjectId(objectId).orElseThrow();
        assertEquals(PrivatePackageStatus.UPLOADED, reloaded.getStatus());
        assertEquals(1024L, reloaded.getActualSize());
        assertEquals(SHA256, reloaded.getActualSha256());
        assertEquals("application/zip", reloaded.getContentType());
        assertNotNull(reloaded.getUploadedAt());

        stale.markUploaded(1024L, SHA256, "\"etag\"", "application/zip", Instant.now());
        assertFalse(privatePackageRepository.updateAuthorizedToUploaded(stale));
    }

    @Test
    @DisplayName("AUTHORIZED → FAILED 保存稳定原因与观察元数据")
    void conditionalFailure() {
        String objectId = UUID.randomUUID().toString();
        privatePackageRepository.insert(authorized(objectId, "request-failed", key(objectId)));
        PrivatePackageObject current = privatePackageRepository.findByObjectId(objectId).orElseThrow();
        current.markFailed(PrivatePackageFailureReason.DIGEST_MISMATCH, 2048L, SHA256, "\"etag\"", Instant.now());
        assertTrue(privatePackageRepository.updateAuthorizedToFailed(current));

        PrivatePackageObject reloaded = privatePackageRepository.findByObjectId(objectId).orElseThrow();
        assertEquals(PrivatePackageStatus.FAILED, reloaded.getStatus());
        assertEquals(PrivatePackageFailureReason.DIGEST_MISMATCH, reloaded.getFailureReason());
        assertEquals(2048L, reloaded.getActualSize());
        assertNull(reloaded.getUploadedAt());
    }

    @Test
    @DisplayName("过期：单对象条件更新与小批量扫描均只改状态，不删除历史")
    void expirationUpdatesStateOnly() {
        Instant past = Instant.now().minusSeconds(3600);
        String expiredObjectId = UUID.randomUUID().toString();
        privatePackageRepository.insert(authorized(expiredObjectId, "request-expired", key(expiredObjectId), past));
        PrivatePackageObject current = privatePackageRepository.findByObjectId(expiredObjectId).orElseThrow();
        current.markExpired(Instant.now());
        assertTrue(privatePackageRepository.updateAuthorizedToExpired(current));
        assertEquals(PrivatePackageStatus.EXPIRED,
                privatePackageRepository.findByObjectId(expiredObjectId).orElseThrow().getStatus());

        String scanObjectId = UUID.randomUUID().toString();
        privatePackageRepository.insert(authorized(scanObjectId, "request-scan", key(scanObjectId), past));
        assertTrue(privatePackageRepository.expireAuthorizedBatch(Instant.now(), 100) >= 1);
        assertEquals(PrivatePackageStatus.EXPIRED,
                privatePackageRepository.findByObjectId(scanObjectId).orElseThrow().getStatus());
    }

    @Test
    @DisplayName("删除：AUTHORIZED/UPLOADED 条件更新 DELETED 并记录操作人")
    void deletionKeepsMetadata() {
        String authorizedId = UUID.randomUUID().toString();
        privatePackageRepository.insert(authorized(authorizedId, "request-delete-a", key(authorizedId)));
        PrivatePackageObject authorized = privatePackageRepository.findByObjectId(authorizedId).orElseThrow();
        authorized.markDeleted("1001", Instant.now());
        assertTrue(privatePackageRepository.updateAuthorizedToDeleted(authorized));
        PrivatePackageObject deleted = privatePackageRepository.findByObjectId(authorizedId).orElseThrow();
        assertEquals(PrivatePackageStatus.DELETED, deleted.getStatus());
        assertEquals("1001", deleted.getDeleteBy());
        assertNotNull(deleted.getDeleteTime());

        String uploadedId = UUID.randomUUID().toString();
        privatePackageRepository.insert(authorized(uploadedId, "request-delete-u", key(uploadedId)));
        PrivatePackageObject uploaded = privatePackageRepository.findByObjectId(uploadedId).orElseThrow();
        uploaded.markUploaded(1024L, SHA256, "\"etag\"", "application/zip", Instant.now());
        assertTrue(privatePackageRepository.updateAuthorizedToUploaded(uploaded));
        PrivatePackageObject latest = privatePackageRepository.findByObjectId(uploadedId).orElseThrow();
        latest.markDeleted("1002", Instant.now());
        assertTrue(privatePackageRepository.updateUploadedToDeleted(latest));
        PrivatePackageObject uploadedDeleted = privatePackageRepository.findByObjectId(uploadedId).orElseThrow();
        assertEquals(PrivatePackageStatus.DELETED, uploadedDeleted.getStatus());
        assertEquals(1024L, uploadedDeleted.getActualSize());
    }

    @Test
    @DisplayName("搜索：调用方隔离、过滤条件、排除 DELETED 并固定 id DESC")
    void searchEnforcesFiltersAndOrdering() {
        Instant now = Instant.now();
        String firstId = UUID.randomUUID().toString();
        String secondId = UUID.randomUUID().toString();
        privatePackageRepository.insert(authorized(firstId, "request-search-1", key(firstId), now));
        privatePackageRepository.insert(authorized(secondId, "request-search-2", key(secondId),
                now.plusSeconds(10)));
        String otherId = UUID.randomUUID().toString();
        privatePackageRepository.insert(PrivatePackageObject.authorized(otherId, StorageProvider.TENCENT_COS,
                "ap-guangzhou", BUCKET, OTHER_CALLER, PrivatePackageBusinessType.MDM_VEHICLE_BODY_PACKAGE,
                "request-other", key(otherId), "application/zip", 1024L, SHA256,
                now.plusSeconds(900), now));

        PageHelper.startPage(1, 10);
        List<PrivatePackageObject> results = privatePackageRepository.search(PrivatePackageSearchCriteria.builder()
                .callerService(CALLER)
                .businessType(PrivatePackageBusinessType.MDM_VEHICLE_BODY_PACKAGE)
                .beginTime(now.minusSeconds(1))
                .endTime(now.plusSeconds(3600))
                .build());
        assertEquals(2, results.size());
        assertTrue(results instanceof Page<?>);
        assertEquals(secondId, results.get(0).getObjectId());
        assertEquals(firstId, results.get(1).getObjectId());
        assertFalse(results.stream().anyMatch(item -> OTHER_CALLER.equals(item.getCallerService())));

        PageHelper.startPage(1, 10);
        List<PrivatePackageObject> byRequest = privatePackageRepository.search(PrivatePackageSearchCriteria.builder()
                .callerService(CALLER)
                .requestId("request-search-1")
                .build());
        assertEquals(1, byRequest.size());

        String deletedId = UUID.randomUUID().toString();
        privatePackageRepository.insert(authorized(deletedId, "request-deleted", key(deletedId)));
        PrivatePackageObject toDelete = privatePackageRepository.findByObjectId(deletedId).orElseThrow();
        toDelete.markDeleted("1001", Instant.now());
        assertTrue(privatePackageRepository.updateAuthorizedToDeleted(toDelete));

        PageHelper.startPage(1, 10);
        List<PrivatePackageObject> excludeDeleted = privatePackageRepository.search(
                PrivatePackageSearchCriteria.builder()
                        .callerService(CALLER)
                        .excludeDeleted(true)
                        .build());
        assertFalse(excludeDeleted.stream().anyMatch(item -> deletedId.equals(item.getObjectId())));

        PageHelper.startPage(1, 1);
        List<PrivatePackageObject> firstPage = privatePackageRepository.search(
                PrivatePackageSearchCriteria.builder().callerService(CALLER).build());
        assertEquals(1, firstPage.size());
        assertTrue(((Page<?>) firstPage).getTotal() >= 3);
    }

    private PrivatePackageObject authorized(String objectId, String requestId, String objectKey) {
        return authorized(objectId, requestId, objectKey, Instant.now());
    }

    private PrivatePackageObject authorized(String objectId, String requestId, String objectKey,
                                            Instant authorizedAt) {
        return PrivatePackageObject.authorized(objectId, StorageProvider.TENCENT_COS, "ap-guangzhou", BUCKET,
                CALLER, PrivatePackageBusinessType.MDM_VEHICLE_BODY_PACKAGE, requestId, objectKey,
                "application/zip", 1024L, SHA256, authorizedAt.plusSeconds(900), authorizedAt);
    }

    private String key(String objectId) {
        return "packages/edd-mdm/MDM_VEHICLE_BODY_PACKAGE/20261203/" + objectId;
    }

    @SpringBootConfiguration
    @ImportAutoConfiguration({DataSourceAutoConfiguration.class, DataSourceTransactionManagerAutoConfiguration.class,
            TransactionAutoConfiguration.class, FlywayAutoConfiguration.class, MyBatisPlusConfig.class,
            com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration.class,
            com.baomidou.mybatisplus.autoconfigure.MybatisPlusLanguageDriverAutoConfiguration.class,
            com.github.pagehelper.autoconfigure.PageHelperAutoConfiguration.class})
    @MapperScan("net.hwyz.iov.cloud.edd.oss.service.infrastructure.persistence.mapper")
    @ComponentScan(basePackageClasses = PrivatePackageRepositoryImpl.class)
    @Import(MyBatisMetaObjectHandler.class)
    static class TestApplication {
    }

}
