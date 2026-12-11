package com.mimo.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.mimo.common.BusinessException;
import com.mimo.common.Result;
import com.mimo.common.ResultCode;
import com.mimo.dto.UserDTO.*;
import com.mimo.entity.User;
import com.mimo.mapper.UserMapper;
import com.mimo.service.AccessControlService;
import com.mimo.service.UserAdminService;
import com.mimo.dto.UserAdminDTO.DeleteSelfRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    /**
     * 管理范围判定（徽标 / 全员任务流入口的唯一来源）。
     * 前端看不到旧字段兜底，自己算会算错，所以结论由后端给。
     */
    private final AccessControlService accessControlService;
    /** 自助注销（v2.22.38）：本人 + 密码确认，规则与后台删除完全一致 */
    private final UserAdminService userAdminService;

    @GetMapping("/profile")
    public Result<ProfileVO> profile(Authentication auth) {
        Long userId = getLongPrincipal(auth);
        User user = userMapper.selectById(userId);
        if (user == null) throw new BusinessException(ResultCode.USER_NOT_FOUND);
        ProfileVO vo = new ProfileVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setEmail(user.getEmail());
        vo.setAvatar(user.getAvatar());
        vo.setRole(user.getRole());
        vo.setAdminScope(accessControlService.resolveAdminScope(userId));
        vo.setCreatedAt(user.getCreatedAt() != null ? user.getCreatedAt().toString() : "");
        return Result.success(vo);
    }

    @PutMapping("/profile")
    public Result<Void> updateProfile(@Valid @RequestBody UpdateProfileRequest request, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        User user = userMapper.selectById(userId);
        if (user == null) throw new BusinessException(ResultCode.USER_NOT_FOUND);
        if (request.getUsername() != null) {
            // 检查用户名是否已被他人使用
            User existing = userMapper.selectOne(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<User>()
                            .eq(User::getUsername, request.getUsername())
                            .ne(User::getId, userId));
            if (existing != null) throw new BusinessException(ResultCode.USERNAME_EXISTS);
            user.setUsername(request.getUsername());
        }
        if (request.getEmail() != null) {
            User existing = userMapper.selectOne(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<User>()
                            .eq(User::getEmail, request.getEmail())
                            .ne(User::getId, userId));
            if (existing != null) throw new BusinessException(ResultCode.EMAIL_EXISTS);
            user.setEmail(request.getEmail());
        }
        if (request.getAvatar() != null) user.setAvatar(request.getAvatar());
        userMapper.updateById(user);
        return Result.successMessage("更新成功");
    }

    @PutMapping("/password")
    public Result<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        User user = userMapper.selectById(userId);
        if (user == null) throw new BusinessException(ResultCode.USER_NOT_FOUND);
        if (!passwordEncoder.matches(request.getOldPassword(), user.getPassword())) {
            throw new BusinessException(ResultCode.PASSWORD_ERROR);
        }
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userMapper.updateById(user);
        return Result.successMessage("密码修改成功");
    }

    /**
     * 搜索用户（用于邀请成员等场景）
     */
    @GetMapping("/search")
    public Result<List<UserSearchVO>> searchUsers(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "false") boolean includeDisabled) {
        LambdaQueryWrapper<User> qw = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            // v2.22.39：原来的 `like(用户名).or().like(邮箱)` 没加括号，一旦再拼别的条件（下面这条就是这样）
            // 就会变成 `A AND B OR C` —— SQL 里 AND 先算，于是"已停用的人照样漏出来"。这里用 and(...) 分组。
            String k = keyword.trim();
            qw.and(w -> w.like(User::getUsername, k).or().like(User::getEmail, k));
        }
        if (!includeDisabled) {
            // 默认只给"还能进来的人"：这个接口是给"选一个人来干活/邀请进团队"用的，
            // 把一个进不来的人列出来，用户选了之后那张卡永远不动 —— 界面在撒谎。
            qw.eq(User::getStatus, "ACTIVE");
        }
        qw.orderByAsc(User::getId).last("LIMIT 20");
        List<UserSearchVO> list = userMapper.selectList(qw).stream().map(u -> {
            UserSearchVO vo = new UserSearchVO();
            vo.setId(u.getId());
            vo.setUsername(u.getUsername());
            vo.setEmail(u.getEmail());
            vo.setAvatar(u.getAvatar());
            vo.setStatus(u.getStatus() == null ? "ACTIVE" : u.getStatus());
            return vo;
        }).collect(Collectors.toList());
        return Result.success(list);
    }

    /**
     * 注销我的账号（v2.22.38）。不可恢复。
     *
     * <p>规则和后台删除同一套（群主 / 项目负责人 / 手上有活 都要先处理），
     * 否则"管理员删得掉、我自己删不掉"就是另一套口径。
     */
    @DeleteMapping("/account")
    public Result<com.mimo.dto.UserAdminDTO.DeleteUserResult> deleteMyAccount(
            @RequestBody DeleteSelfRequest request, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        boolean force = request != null && request.isForce();
        String password = request == null ? null : request.getPassword();
        com.mimo.dto.UserAdminDTO.DeleteUserResult r = userAdminService.deleteSelf(userId, password, force);
        return Result.success("账号已注销", r);
    }

    private Long getLongPrincipal(Authentication auth) {
        Object p = auth.getPrincipal();
        if (p instanceof Number) return ((Number) p).longValue();
        throw new BusinessException(ResultCode.UNAUTHORIZED, "未登录或登录状态异常");
    }
}
