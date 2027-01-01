package com.mimo.controller;

import com.mimo.common.BusinessException;
import com.mimo.common.Result;
import com.mimo.common.ResultCode;
import com.mimo.service.SprintAdjustmentService;
import com.mimo.service.SprintAdjustmentService.Adjustment;
import com.mimo.service.SprintAdjustmentService.Receipt;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/sprints")
public class SprintAdjustmentController {
    private final SprintAdjustmentService adjustments;

    @PostMapping("/{id}/adjustments")
    public Result<Receipt> adjust(@PathVariable Long id, @Valid @RequestBody Adjustment plan,
                                  Authentication auth) {
        if (!(auth.getPrincipal() instanceof Number user)) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "未登录或登录状态异常");
        }
        return Result.success(adjustments.apply(id, plan, user.longValue()));
    }
}
