package com.mimo.job;

import com.mimo.service.RecycleBinPurgeService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 回收站保留期清理的定时任务（v2.22.42）。
 *
 * <p>这个类**只做一件事**：按 cron 叫醒 {@link RecycleBinPurgeService#runScheduled()}。
 * 业务判断（开关、保留期、提醒、台账、跳过）全在 Service 里 —— 因为那些都是要单测的，
 * 而"被闹钟叫醒"这件事不需要单测。
 *
 * <p>开关是 {@code mimo.recycle-bin.auto-purge-enabled}，**默认关**：
 * 升级之后自己开始删数据不是特性。关着时这里每分钟被叫醒也只会打一行 debug 日志。
 */
@Component
@RequiredArgsConstructor
public class RecycleBinPurgeJob {

    private final RecycleBinPurgeService recycleBinPurgeService;

    @Scheduled(cron = "${mimo.recycle-bin.purge-cron:0 30 3 * * *}")
    public void purgeExpired() {
        recycleBinPurgeService.runScheduled();
    }
}
