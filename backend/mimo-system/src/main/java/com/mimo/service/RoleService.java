package com.mimo.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.RoleDTO;
import com.mimo.entity.Permission;
import com.mimo.entity.Role;
import com.mimo.entity.RolePermission;
import com.mimo.entity.UserRole;
import com.mimo.mapper.PermissionMapper;
import com.mimo.mapper.RoleMapper;
import com.mimo.mapper.RolePermissionMapper;
import com.mimo.mapper.UserRoleMapper;
import com.mimo.support.RequestScopedCache;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class RoleService {

    /** 超级管理员角色编码：判定时直通，不看 permissions 表 */
    public static final String SUPER_ADMIN_CODE = "SUPER_ADMIN";

    private final RoleMapper roleMapper;
    private final PermissionMapper permissionMapper;
    private final RolePermissionMapper rolePermissionMapper;
    private final UserRoleMapper userRoleMapper;

    // ==================== 角色管理 ====================

    public List<RoleDTO.RoleVO> listRoles() {
        return roleMapper.findAllOrdered().stream().map(this::toVO).toList();
    }

    public RoleDTO.RoleVO getRole(Integer id) {
        Role r = roleMapper.selectById(id);
        if (r == null) throw new BusinessException(ResultCode.NOT_FOUND, "角色不存在");
        return toVO(roleMapper.selectById(id));
    }

    @Transactional
    public RoleDTO.RoleVO saveRole(RoleDTO.SaveRoleRequest req) {
        if (req.getId() == null) {
            // 新建
            Role r = new Role();
            r.setName(req.getName());
            r.setCode(req.getCode());
            r.setIsSystem(0);
            r.setDescription(req.getDescription());
            r.setSortOrder(req.getSortOrder() == null ? 99 : req.getSortOrder());
            roleMapper.insert(r);
            replaceRolePermissions(r.getId(), req.getPermissions());
            RequestScopedCache.invalidate(RequestScopedCache.Namespace.PERMISSION);
            return getRole(r.getId());
        }
        // 更新
        Role r = roleMapper.selectById(req.getId());
        if (r == null) throw new BusinessException(ResultCode.NOT_FOUND, "角色不存在");
        if (r.getIsSystem() == 1 && req.getCode() != null && !req.getCode().equals(r.getCode())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "系统内置角色编码不可修改");
        }
        r.setName(req.getName());
        r.setDescription(req.getDescription());
        if (r.getIsSystem() == 0) {
            r.setCode(req.getCode());
        }
        r.setSortOrder(req.getSortOrder() == null ? r.getSortOrder() : req.getSortOrder());
        roleMapper.updateById(r);
        replaceRolePermissions(r.getId(), req.getPermissions());
        RequestScopedCache.invalidate(RequestScopedCache.Namespace.PERMISSION);
        return getRole(r.getId());
    }

    @Transactional
    public void deleteRole(Integer id) {
        Role r = roleMapper.selectById(id);
        if (r == null) return;
        if (r.getIsSystem() == 1) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "系统内置角色不可删除");
        }
        // 检查是否有关联用户
        List<UserRole> userRoles = userRoleMapper.selectList(
                Wrappers.<UserRole>lambdaQuery().eq(UserRole::getRoleId, id));
        if (!userRoles.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                    "角色仍关联 " + userRoles.size() + " 个用户，请先解除");
        }
        rolePermissionMapper.delete(
                Wrappers.<RolePermission>lambdaQuery().eq(RolePermission::getRoleId, id));
        roleMapper.deleteById(id);
        RequestScopedCache.invalidate(RequestScopedCache.Namespace.PERMISSION);
    }

    // ==================== 权限查询 ====================

    public List<RoleDTO.PermissionVO> listPermissions() {
        return permissionMapper.selectList(null).stream()
                .sorted(Comparator.comparingInt(Permission::getSortOrder))
                .map(this::toPermVO).toList();
    }

    public List<RoleDTO.PermissionVO> listPermissionsByModule() {
        return listPermissions();
    }

    // ==================== 用户-角色分配 ====================

    @Transactional
    public void assignRole(RoleDTO.AssignRoleRequest req) {
        Role r = roleMapper.selectById(req.getRoleId());
        if (r == null) throw new BusinessException(ResultCode.NOT_FOUND, "角色不存在");
        if (!"GLOBAL".equals(req.getScopeType()) && req.getScopeId() == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                    "非 GLOBAL scope 必须提供 scopeId");
        }
        // 幂等：已存在则跳过。
        // 注意 GLOBAL 行的 scope_id 是 NULL，必须用 IS NULL 判断——以前写的是
        // `.eq(req.getScopeId() == null, UserRole::getScopeId, null)`，生成的 SQL 是 `scope_id = NULL`，
        // 永远不成立，于是每次调用都插一行（BUG-098）。表上的唯一键对 NULL 也不生效。
        var wrapper = Wrappers.<UserRole>lambdaQuery()
                .eq(UserRole::getUserId, req.getUserId())
                .eq(UserRole::getRoleId, req.getRoleId())
                .eq(UserRole::getScopeType, req.getScopeType());
        if (req.getScopeId() == null) {
            wrapper.isNull(UserRole::getScopeId);
        } else {
            wrapper.eq(UserRole::getScopeId, req.getScopeId());
        }
        Long existCount = userRoleMapper.selectCount(wrapper);
        if (existCount != null && existCount > 0) return; // 已存在，幂等
        UserRole ur = new UserRole();
        ur.setUserId(req.getUserId());
        ur.setRoleId(req.getRoleId());
        ur.setScopeType(req.getScopeType());
        ur.setScopeId(req.getScopeId());
        userRoleMapper.insert(ur);
        // 同一个请求里"先授权、再判定"不能读到旧答案
        RequestScopedCache.invalidate(RequestScopedCache.Namespace.PERMISSION);
    }

    @Transactional
    public void revokeRole(Long userId, Integer roleId, String scopeType, Long scopeId) {
        userRoleMapper.delete(Wrappers.<UserRole>lambdaQuery()
                .eq(UserRole::getUserId, userId)
                .eq(UserRole::getRoleId, roleId)
                .eq(UserRole::getScopeType, scopeType)
                .eq(scopeId != null, UserRole::getScopeId, scopeId));
        RequestScopedCache.invalidate(RequestScopedCache.Namespace.PERMISSION);
    }

    public List<RoleDTO.RoleVO> listUserRoles(Long userId) {
        List<UserRole> userRoles = userRoleMapper.findByUser(userId);
        if (userRoles.isEmpty()) return Collections.emptyList();
        Set<Integer> roleIds = userRoles.stream().map(UserRole::getRoleId).collect(Collectors.toSet());
        return roleMapper.selectBatchIds(roleIds).stream().map(this::toVO).toList();
    }

    /**
     * 查询用户的所有角色分配记录（含 scope 信息），用于 UI 展示与精准撤销
     */
    public List<RoleDTO.UserRoleAssignmentVO> listUserAssignments(Long userId) {
        List<UserRole> userRoles = userRoleMapper.findByUser(userId);
        if (userRoles.isEmpty()) return Collections.emptyList();
        Set<Integer> roleIds = userRoles.stream().map(UserRole::getRoleId).collect(Collectors.toSet());
        Map<Integer, Role> roleMap = roleMapper.selectBatchIds(roleIds).stream()
                .collect(Collectors.toMap(Role::getId, r -> r));
        return userRoles.stream()
                .map(ur -> {
                    Role r = roleMap.get(ur.getRoleId());
                    if (r == null) return null;
                    RoleDTO.UserRoleAssignmentVO vo = new RoleDTO.UserRoleAssignmentVO();
                    vo.setUserRoleId(ur.getId().intValue());
                    vo.setUserId(ur.getUserId());
                    vo.setId(r.getId());
                    vo.setName(r.getName());
                    vo.setCode(r.getCode());
                    vo.setIsSystem(r.getIsSystem());
                    vo.setDescription(r.getDescription());
                    vo.setScopeType(ur.getScopeType());
                    vo.setScopeId(ur.getScopeId());
                    vo.setAssignedAt(ur.getCreatedAt());
                    return vo;
                })
                .filter(Objects::nonNull)
                .toList();
    }

    // ==================== 权限校验核心 ====================

    /**
     * 判断用户在某 scope 下是否有权限
     *
     * @param userId   用户 ID
     * @param code     权限编码
     * @param scopeType 'GLOBAL'/'TEAM'/'PROJECT'
     * @param scopeId  scope 对应 ID，GLOBAL 时传 null
     *                  - PROJECT scope 时为 projectId，会自动叠加项目所属 team 的权限
     *                  - TEAM scope 时为 teamId，叠加 GLOBAL
     */
    public boolean hasPermission(Long userId, String code, String scopeType, Long scopeId) {
        // 一次请求里同一个问题只问一次（v2.22.11，BUG-167）：`@Permission` 切面、各个 Service 的
        // "我能不能改这个"、批量判定内部的逐团队调用，问的是同一件事；每次 2~3 条 SQL。
        return RequestScopedCache.get(RequestScopedCache.Namespace.PERMISSION,
                "has:" + userId + "|" + code + "|" + scopeType + "|" + scopeId,
                () -> computeHasPermission(userId, code, scopeType, scopeId));
    }

    private boolean computeHasPermission(Long userId, String code, String scopeType, Long scopeId) {
        // SUPER_ADMIN 直通（查找 GLOBAL 角色中是否有 SUPER_ADMIN）
        List<RoleDTO.RoleVO> userRoles = listUserRoles(userId);
        boolean isSuper = userRoles.stream().anyMatch(r -> "SUPER_ADMIN".equals(r.getCode()));
        if (isSuper) return true;

        List<Permission> perms;
        if ("PROJECT".equals(scopeType) && scopeId != null) {
            // 项目级校验：三层叠加 GLOBAL + 项目所属 TEAM + PROJECT
            perms = permissionMapper.findByUserForProject(userId, scopeId);
        } else if ("TEAM".equals(scopeType) && scopeId != null) {
            // 团队级校验：叠加 GLOBAL + TEAM
            perms = permissionMapper.findByUserAndScope(userId, scopeId);
        } else {
            // GLOBAL scope：仅查全局角色权限
            perms = permissionMapper.findByUserAndScope(userId, 0L);
        }
        return perms.stream().anyMatch(p -> p.getCode().equals(code));
    }

    /**
     * 简化版：仅校验 GLOBAL + 指定 scope
     */
    public boolean hasPermission(Long userId, String code) {
        return hasPermission(userId, code, "GLOBAL", null);
    }

    /**
     * 批量版 {@link #hasPermission(Long, String)}：这批用户里谁拥有该权限码（GLOBAL 作用域）。
     *
     * <p>v2.22.4 起因：`/workbench/team` 逐成员判定管理员，单人判定 6 条 SELECT，
     * 100 个成员 = 606 条查询 / 433ms。批量版条数与人数无关。
     * 口径与单条版一致：SUPER_ADMIN 直通（不依赖 permissions 表里是否配了这条码）。
     */
    public Set<Long> usersWithPermission(Collection<Long> userIds, String code) {
        if (userIds == null || userIds.isEmpty()) return Collections.emptySet();
        // 键里放排好序的 id：同一批人换个顺序问，答案一样，应该命中同一条
        String key = "batch:" + code + "|" + sortedKey(userIds);
        Set<Long> cached = RequestScopedCache.get(RequestScopedCache.Namespace.PERMISSION, key, () -> {
            Set<Long> result = new HashSet<>(permissionMapper.findUserIdsWithGlobalPermission(userIds, code));
            result.addAll(superAdminIds(userIds));
            return Set.copyOf(result);
        });
        // 返回可变副本：调用方（filterTeamAdmins 等）会往里 addAll，共享一份会互相污染
        return new HashSet<>(cached);
    }

    /**
     * 这批人里谁是 SUPER_ADMIN。
     *
     * <p>它跟"问哪个权限码"无关，但以前被塞在 {@link #usersWithPermission} 里，于是问两个权限码
     * 就把同一批人的超级管理员身份查了两遍（`/workbench/team` 上实测 2 条一模一样的 SQL，BUG-166）。
     * 现在按"这批人"缓存，与权限码解耦。
     */
    private Set<Long> superAdminIds(Collection<Long> userIds) {
        return RequestScopedCache.get(RequestScopedCache.Namespace.PERMISSION,
                "superAdmins:" + sortedKey(userIds),
                () -> Set.copyOf(userRoleMapper.findUserIdsByRoleCode(userIds, SUPER_ADMIN_CODE)));
    }

    /**
     * 批量版 {@link #hasPermission(Long, String, String, Long)}：叠加 GLOBAL + 指定作用域。
     *
     * <p>注意 GLOBAL 已经被 {@link #usersWithPermission} 覆盖，这里只补作用域那一层，
     * 所以只需要一条 SQL（作用域查询本身包含 GLOBAL，取并集不会漏也不会多）。
     */
    public Set<Long> usersWithPermissionInScope(Collection<Long> userIds, String code,
                                                String scopeType, Long scopeId) {
        if (userIds == null || userIds.isEmpty()) return Collections.emptySet();
        // 这里以前每个作用域都重跑一遍 `usersWithPermission`（2 条 SQL），N 个团队就是 2N 条
        // 完全重复的查询（BUG-166）。现在那次调用自己也走请求级缓存，只剩作用域这一条是真新的。
        Set<Long> result = new HashSet<>(usersWithPermission(userIds, code));
        if (scopeId == null || (!"TEAM".equals(scopeType) && !"PROJECT".equals(scopeType))) {
            return result;
        }
        String key = "scope:" + code + "|" + scopeType + "|" + scopeId + "|" + sortedKey(userIds);
        result.addAll(RequestScopedCache.get(RequestScopedCache.Namespace.PERMISSION, key,
                () -> Set.copyOf(permissionMapper.findUserIdsWithPermissionInScope(userIds, code, scopeId))));
        return result;
    }

    /** 把 id 集合拼成稳定 key（排序后逗号连），顺序不同不该算两个问题 */
    private static String sortedKey(Collection<Long> ids) {
        return ids.stream().filter(Objects::nonNull).distinct().sorted()
                .map(String::valueOf).collect(Collectors.joining(","));
    }

    // ==================== 辅助方法 ====================

    private void replaceRolePermissions(Integer roleId, List<String> permCodes) {
        rolePermissionMapper.delete(
                Wrappers.<RolePermission>lambdaQuery().eq(RolePermission::getRoleId, roleId));
        if (permCodes == null || permCodes.isEmpty()) return;
        List<Permission> all = permissionMapper.selectList(null);
        Map<String, Integer> codeToId = all.stream()
                .collect(Collectors.toMap(Permission::getCode, Permission::getId));
        for (String code : permCodes) {
            Integer pid = codeToId.get(code);
            if (pid == null) {
                log.warn("跳过未知权限编码: {}", code);
                continue;
            }
            RolePermission rp = new RolePermission();
            rp.setRoleId(roleId);
            rp.setPermissionId(pid);
            rolePermissionMapper.insert(rp);
        }
    }

    private RoleDTO.RoleVO toVO(Role r) {
        RoleDTO.RoleVO vo = new RoleDTO.RoleVO();
        vo.setId(r.getId());
        vo.setName(r.getName());
        vo.setCode(r.getCode());
        vo.setIsSystem(r.getIsSystem());
        vo.setDescription(r.getDescription());
        vo.setSortOrder(r.getSortOrder());
        vo.setCreatedAt(r.getCreatedAt());
        List<Permission> perms = permissionMapper.findByRoleId(r.getId());
        vo.setPermissions(perms.stream().map(Permission::getCode).toList());
        return vo;
    }

    private RoleDTO.PermissionVO toPermVO(Permission p) {
        RoleDTO.PermissionVO vo = new RoleDTO.PermissionVO();
        vo.setId(p.getId());
        vo.setCode(p.getCode());
        vo.setName(p.getName());
        vo.setModule(p.getModule());
        vo.setDescription(p.getDescription());
        vo.setSortOrder(p.getSortOrder());
        return vo;
    }
}
