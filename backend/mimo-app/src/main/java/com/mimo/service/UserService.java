package com.mimo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.LoginRequest;
import com.mimo.dto.LoginResponse;
import com.mimo.dto.RegisterRequest;
import com.mimo.entity.User;
import com.mimo.entity.UserLevel;
import com.mimo.mapper.UserMapper;
import com.mimo.mapper.UserLevelMapper;
import com.mimo.util.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Service
public class UserService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final UserLevelMapper userLevelMapper;
    /** 登录响应里带上管理范围，前端徽标不用等 /user/profile 回来才出现 */
    private final AccessControlService accessControlService;
    @Autowired(required = false)
    private StringRedisTemplate redisTemplate;

    /** 单设备登录开关（默认关，见 JwtAuthenticationFilter 里的说明） */
    @Value("${mimo.security.single-device-login:false}")
    private boolean singleDeviceLogin;

    public UserService(UserMapper userMapper, PasswordEncoder passwordEncoder, JwtUtil jwtUtil,
                       UserLevelMapper userLevelMapper, AccessControlService accessControlService) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.userLevelMapper = userLevelMapper;
        this.accessControlService = accessControlService;
    }

    public LoginResponse login(LoginRequest request) {
        User user = userMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getUsername, request.getUsername()));
        if (user == null) {
            // 找不到人：先分清楚"从来没有这个人"和"这个人的账号被删了"。
            // 都回一句"用户不存在"就是撒谎 —— 当事人明明记得自己注册过，只是被注销了，
            // 他需要的答案是"账号已删除、用户名不能再用"（v2.22.38）。
            if (userMapper.countDeletedByUsername(request.getUsername()) > 0) {
                throw new BusinessException(ResultCode.USER_DELETED,
                        "这个账号已被删除，无法登录；用户名也不再可用，请用别的用户名重新注册");
            }
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }
        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new BusinessException(ResultCode.PASSWORD_ERROR);
        }
        // 停用账号（v2.22.38）：密码对，但门是关着的 —— 必须说清是"停用"，不能糊成"密码错误"。
        // 登录这条路没有 token，过滤器管不到它，所以这里单独判。
        if (!"ACTIVE".equals(user.getStatus())) {
            String reason = user.getDisabledReason();
            throw new BusinessException(ResultCode.USER_DISABLED,
                    "账号已被停用"
                            + (reason == null || reason.isBlank() ? "" : "：" + reason)
                            + "。请联系管理员恢复后再登录");
        }
        String token = jwtUtil.generateToken(user.getId(), user.getUsername(), user.getRole());

        // 单设备登录：开关打开且 Redis 可用时，把新 Token 存进 Redis（旧 Token 随即失效）
        if (singleDeviceLogin && redisTemplate != null) {
            redisTemplate.opsForValue().set(
                    "mimo:token:" + user.getId(),
                    token,
                    24, TimeUnit.HOURS);
        }

        LoginResponse.UserInfo info = LoginResponse.UserInfo.builder()
                .id(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .avatar(user.getAvatar())
                .role(user.getRole())
                .adminScope(accessControlService.resolveAdminScope(user.getId()))
                .build();

        return LoginResponse.builder()
                .token(token)
                .userInfo(info)
                .build();
    }

    public void register(RegisterRequest request) {
        // 检查用户名是否存在。注意 `exists` 走的是 `@TableLogic`，**看不见已删除账号** ——
        // 而唯一键 `uk_username` 仍然占着它。v2.22.38 起专门查一次"墓碑"，
        // 否则用户会看到"用户名已存在"却怎么也搜不到这个人（界面在撒谎）。
        if (userMapper.exists(new LambdaQueryWrapper<User>().eq(User::getUsername, request.getUsername()))) {
            throw new BusinessException(ResultCode.USERNAME_EXISTS);
        }
        if (userMapper.countDeletedByUsername(request.getUsername()) > 0) {
            throw new BusinessException(ResultCode.USERNAME_EXISTS,
                    "这个用户名属于一个已删除的账号，不能再次使用，请换一个");
        }
        // 检查邮箱是否存在
        if (userMapper.exists(new LambdaQueryWrapper<User>().eq(User::getEmail, request.getEmail()))) {
            throw new BusinessException(ResultCode.EMAIL_EXISTS);
        }
        if (userMapper.countDeletedByEmail(request.getEmail()) > 0) {
            throw new BusinessException(ResultCode.EMAIL_EXISTS,
                    "这个邮箱属于一个已删除的账号，不能再次使用，请换一个");
        }
        User user = new User();
        user.setUsername(request.getUsername());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setEmail(request.getEmail());
        user.setRole("ROLE_MEMBER");
        userMapper.insert(user);

        // 自动创建默认 L1 铭牌
        UserLevel level = new UserLevel();
        level.setUserId(user.getId());
        level.setLevel(1);
        level.setLevelName("L1");
        level.setBadgeColor("#909399");
        level.setBadgeIcon(null);
        userLevelMapper.insert(level);
    }
}
