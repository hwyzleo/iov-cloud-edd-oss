package net.hwyz.iov.cloud.edd.oss.service.adapter.task.scheduler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.edd.oss.service.application.service.PrivatePackageAppService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * 私有资源包授权过期扫描任务（EDD-OSS-DSN-CR-005 §4.2、§9.3）。
 * <p>
 * 仅将到期的 AUTHORIZED 记录条件更新为 EXPIRED；不删除 COS 对象、不删除历史记录、
 * 不改变 UPLOADED 事实。
 *
 * @author hwyz_leo
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PrivatePackageExpirationScheduler {

    private final PrivatePackageAppService privatePackageAppService;

    /**
     * 小批量扫描并过期到期记录。
     */
    @Scheduled(fixedDelayString = "${oss.private-package.expiration-scan-interval-seconds:60}000",
            initialDelayString = "${oss.private-package.expiration-scan-interval-seconds:60}000")
    public void expireAuthorizedObjects() {
        try {
            privatePackageAppService.expireAuthorizedBatch(Instant.now());
        } catch (RuntimeException exception) {
            log.error("私有资源包过期扫描失败", exception);
        }
    }

}
