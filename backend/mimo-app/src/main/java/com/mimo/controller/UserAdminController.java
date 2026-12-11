package com.mimo.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.mimo.common.BusinessException;
import com.mimo.common.Result;
import com.mimo.common.ResultCode;
import com.mimo.dto.UserAdminDTO.DeleteUserResult;
import com.mimo.dto.UserAdminDTO.DisableRequest;
import com.mimo.dto.UserAdminDTO.DeleteSelfRequest;
import com.mimo.dto.UserAdminDTO.HandoverRequest;
import com.mimo.dto.UserAdminDTO.UserAdminVO;
import com.mimo.service.UserAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import java.util.List;

/**
 * 账号管理（v2.22.38）：停用 / 恢复 / 删除。
 *
 * <p>路径放在 {@code /api/admin/users} 下而不是 {@code /api/user}：
 * 前者是"管理别人的账号"（要有管理范围），后者是"我自己的账号"。
 * 混在一个前缀里最容易出的事就是"顺手把管理接口放进了个人接口" —— 边界要写在 URL 上。
 */
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class UserAdminController {

    private final UserAdminService userAdminService;

    /** 账号列表：系统管理员看全部；团队管理员只看自己管理的团队里的人 */
    @GetMapping
    public Result<IPage<UserAdminVO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "page 从 1 开始") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "size 至少 1")
            @Max(value = 100, message = "账号列表一次最多 100 条") int size,
            Authentication auth) {
        return Result.success(userAdminService.list(keyword, status, page, size, userId(auth)));
    }

    @GetMapping("/{id}")
    public Result<UserAdminVO> detail(@PathVariable Long id, Authentication auth) {
        return Result.success(userAdminService.detail(id, userId(auth)));
    }

    /** 停用：下一次请求就进不来（token 不回收也不影响） */
    @PutMapping("/{id}/disable")
    public Result<UserAdminVO> disable(@PathVariable Long id,
                                       @RequestBody(required = false) DisableRequest request,
                                       Authentication auth) {
        String reason = request == null ? null : request.getReason();
        UserAdminVO vo = userAdminService.disable(id, reason, userId(auth));
        return Result.success("已停用「" + vo.getUsername() + "」，他下一次请求就会被拦下", vo);
    }

    @PutMapping("/{id}/enable")
    public Result<UserAdminVO> enable(@PathVariable Long id, Authentication auth) {
        UserAdminVO vo = userAdminService.enable(id, userId(auth));
        return Result.success("已恢复「" + vo.getUsername() + "」的登录权限", vo);
    }

    /**
     * 删除账号（不可恢复）。他手上还有未完成工作项时要带 {@code force=true}。
     * 他是团队群主或项目负责人时**一律拒绝**（必须先转交），这两个位置不能靠删除绕过。
     */
    @DeleteMapping("/{id}")
    public Result<DeleteUserResult> delete(@PathVariable Long id,
                                           @RequestParam(defaultValue = "false") boolean force,
                                           Authentication auth) {
        DeleteUserResult r = userAdminService.delete(id, force, userId(auth));
        return Result.success("已删除账号「" + r.getUsername() + "」，" + r.getUnassignedIssueCount()
                + " 个工作项改为未指派", r);
    }

    /**
     * 离职交接（v2.22.39）：把他名下的未完成工作项一次性转给某个人。
     * 接手人不在那些项目里时会**自动加进项目成员**（不然他连卡都看不到）。
     */
    @PostMapping("/{id}/handover")
    public Result<com.mimo.dto.UserAdminDTO.HandoverResult> handover(
            @PathVariable Long id,
            @RequestBody HandoverRequest request,
            Authentication auth) {
        if (request == null || request.getToUserId() == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "要交接给谁？请选择接手人");
        }
        boolean moveIssues = request.getMoveIssues() == null || request.getMoveIssues();
        boolean moveMembers = Boolean.TRUE.equals(request.getMoveMemberships());
        com.mimo.dto.UserAdminDTO.HandoverResult r = userAdminService.handover(
                id, request.getToUserId(), moveIssues, moveMembers, userId(auth));
        return Result.success("已把 " + r.getMovedIssueCount() + " 个工作项交接给「"
                + r.getToUsername() + "」", r);
    }

    private Long userId(Authentication auth) {
        Object p = auth.getPrincipal();
        if (p instanceof Number) return ((Number) p).longValue();
        throw new BusinessException(ResultCode.UNAUTHORIZED, "未登录或登录状态异常");
    }
}
