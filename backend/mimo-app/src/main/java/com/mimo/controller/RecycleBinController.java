package com.mimo.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.mimo.common.Result;
import com.mimo.dto.RecycleBinDTO.RecycleCountVO;
import com.mimo.dto.RecycleBinDTO.RecycleItemVO;
import com.mimo.dto.RecycleBinDTO.PurgeLedgerVO;
import com.mimo.dto.RecycleBinDTO.PurgePlanItemVO;
import com.mimo.dto.RecycleBinDTO.PurgePolicyVO;
import com.mimo.dto.RecycleBinDTO.PurgeResult;
import com.mimo.dto.RecycleBinDTO.PurgeRunResult;
import com.mimo.dto.RecycleBinDTO.RestoreResult;
import com.mimo.dto.RecycleBinDTO.RestoreOptions;
import com.mimo.service.RecycleBinPurgeService;
import com.mimo.service.RecycleBinService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import java.util.List;

/**
 * 回收站（v2.22.41）：列出来 / 还原现场 / 彻底删除。
 *
 * <p>路径用 {@code /api/recycle-bin/{type}/{id}} 而不是三个子资源：
 * 三类的"恢复 / 彻底删除"是**同一件事**（撤销或抹掉一次删除），
 * 差别只在还原时连带还原多少行。放在一个入口里，权限与审计就只需要写一遍。
 *
 * <p>类型只用三个字面值：{@code PROJECT} / {@code SPRINT} / {@code ISSUE}。
 * 写错了是 400 并列出可选值 —— 不让用户对着 404 猜。
 */
@RestController
// 没有 @Validated，方法参数上的 @Min/@Max 就是死代码（消息永远不触发）—— v2.22.42 补上
@Validated
@RequestMapping("/api/recycle-bin")
@RequiredArgsConstructor
public class RecycleBinController {

    private final RecycleBinService recycleBinService;
    private final RecycleBinPurgeService recycleBinPurgeService;

    /** 回收站列表（默认看项目；type 可选 PROJECT / SPRINT / ISSUE） */
    @GetMapping
    public Result<IPage<RecycleItemVO>> list(
            @RequestParam(defaultValue = "PROJECT") String type,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "page 从 1 开始") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "size 至少 1")
            @Max(value = 100, message = "回收站一次最多看 100 条") int size,
            Authentication auth) {
        return Result.success(recycleBinService.list(type, keyword, page, size, userId(auth)));
    }

    /** 三类各有多少条（侧边栏角标 / 页签上的数字） */
    @GetMapping("/counts")
    public Result<RecycleCountVO> counts(Authentication auth) {
        return Result.success(recycleBinService.counts(userId(auth)));
    }

    @GetMapping("/ISSUE/{id}/restore-options")
    public Result<RestoreOptions> restoreOptions(@PathVariable Long id, Authentication auth) {
        return Result.success(recycleBinService.restoreOptions(id, userId(auth)));
    }

    /** 还原。返回体里带"一起还原了多少工作项/迭代"，别只说一句"操作成功" */
    @PostMapping("/{type}/{id}/restore")
    public Result<RestoreResult> restore(@PathVariable String type, @PathVariable Long id,
                                         @RequestParam(required = false) Long columnId,
                                         @RequestParam(required = false) String sprintAction,
                                         Authentication auth) {
        return Result.success(recycleBinService.restore(type, id, userId(auth), columnId, sprintAction));
    }

    /** 彻底删除（不可恢复）—— 只给系统管理员 / 团队管理员 */
    @DeleteMapping("/{type}/{id}")
    public Result<PurgeResult> purge(@PathVariable String type, @PathVariable Long id,
                                     Authentication auth) {
        return Result.success(recycleBinService.purge(type, id, userId(auth)));
    }

    // ═══════════ 保留期策略（v2.22.42）═══════════

    /**
     * 策略本身：清理开没开、保留几天、多久提一次醒、下次什么时候跑。
     *
     * <p>界面必须按这里返回的**实际配置**说话 —— 关着的时候写「数据不会自己消失」，
     * 不能一边关着一边显示"到期自动清理"。
     */
    @GetMapping("/purge-policy")
    public Result<PurgePolicyVO> purgePolicy(Authentication auth) {
        recycleBinPurgeService.requireManager(userId(auth));
        return Result.success(recycleBinPurgeService.policy());
    }

    /** 清理计划：现在跑一次会彻底删掉哪些（删之前先能看清） */
    @GetMapping("/purge-plan")
    public Result<List<PurgePlanItemVO>> purgePlan(
            @RequestParam(required = false) @Min(value = 0, message = "olderThanDays 不能为负") Integer olderThanDays,
            Authentication auth) {
        recycleBinPurgeService.requireManager(userId(auth));
        return Result.success(recycleBinPurgeService.plan(olderThanDays));
    }

    /**
     * 现在清理一次（或只看预览）。
     *
     * <p>只给系统管理员：它以系统身份跨团队执行 —— 团队管理员能让它清自己团队的东西，
     * 却没法阻止它清别人团队的，所以干脆不给。dryRun=true 是纯预览，任何人都不能靠它删数据。
     */
    @PostMapping("/run-purge")
    public Result<PurgeRunResult> runPurge(
            @RequestParam(defaultValue = "true") boolean dryRun,
            @RequestParam(required = false) @Min(value = 0, message = "olderThanDays 不能为负") Integer olderThanDays,
            Authentication auth) {
        Long me = userId(auth);
        recycleBinPurgeService.requireManualRunner(me);
        return Result.success(recycleBinPurgeService.run(olderThanDays, dryRun, me, "MANUAL"));
    }

    /** 台账：最近提醒/清理了些什么（自动清理不是"黑箱"，能一条条查回来） */
    @GetMapping("/purge-ledger")
    public Result<IPage<PurgeLedgerVO>> purgeLedger(
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "page 从 1 开始") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "size 至少 1")
            @Max(value = 100, message = "台账一次最多看 100 条") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String type,
            Authentication auth) {
        return Result.success(recycleBinPurgeService.ledger(page, size, keyword, type, userId(auth)));
    }

    private Long userId(Authentication auth) {
        return Long.valueOf(auth.getName());
    }
}
