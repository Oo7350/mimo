package com.mimo.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.mimo.common.Result;
import com.mimo.dto.RecycleBinDTO.RecycleCountVO;
import com.mimo.dto.RecycleBinDTO.RecycleItemVO;
import com.mimo.dto.RecycleBinDTO.PurgeResult;
import com.mimo.dto.RecycleBinDTO.RestoreResult;
import com.mimo.service.RecycleBinService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;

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
@RequestMapping("/api/recycle-bin")
@RequiredArgsConstructor
public class RecycleBinController {

    private final RecycleBinService recycleBinService;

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

    /** 还原。返回体里带"一起还原了多少工作项/迭代"，别只说一句"操作成功" */
    @PostMapping("/{type}/{id}/restore")
    public Result<RestoreResult> restore(@PathVariable String type, @PathVariable Long id,
                                         Authentication auth) {
        return Result.success(recycleBinService.restore(type, id, userId(auth)));
    }

    /** 彻底删除（不可恢复）—— 只给系统管理员 / 团队管理员 */
    @DeleteMapping("/{type}/{id}")
    public Result<PurgeResult> purge(@PathVariable String type, @PathVariable Long id,
                                     Authentication auth) {
        return Result.success(recycleBinService.purge(type, id, userId(auth)));
    }

    private Long userId(Authentication auth) {
        return Long.valueOf(auth.getName());
    }
}
