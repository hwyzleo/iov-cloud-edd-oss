package net.hwyz.iov.cloud.edd.oss.service.adapter.task;

import net.hwyz.iov.cloud.edd.oss.service.adapter.task.scheduler.PrivatePackageExpirationScheduler;
import net.hwyz.iov.cloud.edd.oss.service.application.service.PrivatePackageAppService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 私有资源包过期扫描任务单元测试（EDD-OSS-DSN-CR-005 §4.2、§9.3）。
 *
 * @author hwyz_leo
 */
class PrivatePackageExpirationSchedulerTest {

    @Test
    @DisplayName("定时任务调用小批量过期，不抛出异常影响调度")
    void invokesExpirationBatch() {
        PrivatePackageAppService appService = mock(PrivatePackageAppService.class);
        when(appService.expireAuthorizedBatch(any(Instant.class))).thenReturn(2);
        PrivatePackageExpirationScheduler scheduler = new PrivatePackageExpirationScheduler(appService);
        scheduler.expireAuthorizedObjects();
        verify(appService).expireAuthorizedBatch(any(Instant.class));
    }

    @Test
    @DisplayName("过期扫描异常被捕获，不中断后续调度")
    void swallowsRuntimeException() {
        PrivatePackageAppService appService = mock(PrivatePackageAppService.class);
        when(appService.expireAuthorizedBatch(any(Instant.class)))
                .thenThrow(new IllegalStateException("db down"));
        PrivatePackageExpirationScheduler scheduler = new PrivatePackageExpirationScheduler(appService);
        assertDoesNotThrow(scheduler::expireAuthorizedObjects);
    }

}
