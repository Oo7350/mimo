package com.mimo.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.mimo.common.BusinessException;
import com.mimo.dto.RoleDTO.AssignRoleRequest;
import com.mimo.entity.Permission;
import com.mimo.entity.Role;
import com.mimo.entity.UserRole;
import com.mimo.mapper.PermissionMapper;
import com.mimo.mapper.RoleMapper;
import com.mimo.mapper.RolePermissionMapper;
import com.mimo.mapper.UserRoleMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RoleServiceTest {

    /**
     * LambdaQueryWrapper 生成 SQL 片段时需要实体元数据（字段名 ↔ 列名）。
     * 纯 Mockito 用例没有 MyBatis 上下文，得手动灌一次，否则 getSqlSegment() 抛
     * "can not find lambda cache for this entity"。
     */
    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, UserRole.class);
    }

    @Mock
    private RoleMapper roleMapper;
    @Mock
    private PermissionMapper permissionMapper;
    @Mock
    private RolePermissionMapper rolePermissionMapper;
    @Mock
    private UserRoleMapper userRoleMapper;

    @Test
    void shouldBypassPermissionChecksForSuperAdmin() {
        when(userRoleMapper.findByUser(1L)).thenReturn(List.of(userRole(1L, "GLOBAL", null)));
        when(roleMapper.selectBatchIds(any())).thenReturn(List.of(role("SUPER_ADMIN")));

        boolean allowed = service().hasPermission(1L, "issue.delete", "PROJECT", 5L);

        assertThat(allowed).isTrue();
        verify(permissionMapper, never()).findByUserForProject(anyLong(), anyLong());
        verify(permissionMapper, never()).findByUserAndScope(anyLong(), anyLong());
    }

    @Test
    void shouldUseProjectScopedStackedPermissions() {
        when(userRoleMapper.findByUser(2L)).thenReturn(List.of(userRole(2L, "PROJECT", 5L)));
        when(roleMapper.selectBatchIds(any())).thenReturn(List.of(role("DEVELOPER")));
        when(permissionMapper.findByUserForProject(2L, 5L)).thenReturn(List.of(permission("issue.move")));

        assertThat(service().hasPermission(2L, "issue.move", "PROJECT", 5L)).isTrue();
        verify(permissionMapper, never()).findByUserAndScope(anyLong(), anyLong());
    }

    @Test
    void shouldReturnFalseWhenScopedPermissionMissing() {
        when(userRoleMapper.findByUser(3L)).thenReturn(List.of(userRole(3L, "TEAM", 8L)));
        when(roleMapper.selectBatchIds(any())).thenReturn(List.of(role("TESTER")));
        when(permissionMapper.findByUserAndScope(3L, 8L)).thenReturn(List.of(permission("issue.view")));

        assertThat(service().hasPermission(3L, "project.delete", "TEAM", 8L)).isFalse();
    }

    @Test
    void shouldFallBackToGlobalScopeWhenNoScopeGiven() {
        when(userRoleMapper.findByUser(4L)).thenReturn(List.of(userRole(4L, "GLOBAL", null)));
        when(roleMapper.selectBatchIds(any())).thenReturn(List.of(role("VIEWER")));
        when(permissionMapper.findByUserAndScope(4L, 0L)).thenReturn(List.of(permission("project.view")));

        assertThat(service().hasPermission(4L, "project.view")).isTrue();
    }

    @Test
    void shouldRejectScopedAssignmentWithoutScopeId() {
        when(roleMapper.selectById(1)).thenReturn(role("DEVELOPER"));
        AssignRoleRequest request = new AssignRoleRequest();
        request.setUserId(2L);
        request.setRoleId(1);
        request.setScopeType("TEAM");

        assertThatThrownBy(() -> service().assignRole(request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("scopeId");

        verify(userRoleMapper, never()).insert(any());
    }

    @Test
    void shouldSkipDuplicatedRoleAssignment() {
        when(roleMapper.selectById(1)).thenReturn(role("DEVELOPER"));
        when(userRoleMapper.selectCount(any())).thenReturn(1L);
        AssignRoleRequest request = new AssignRoleRequest();
        request.setUserId(2L);
        request.setRoleId(1);
        request.setScopeType("GLOBAL");

        service().assignRole(request);

        verify(userRoleMapper, never()).insert(any());
    }

    /**
     * BUG-098 的回归点：GLOBAL 分配的 scope_id 是 NULL，幂等查询必须生成 `scope_id IS NULL`。
     * 以前用 `.eq(condition, col, null)` 会拼出 `scope_id = NULL`，永远查不到已存在的行，
     * 于是每次调用都插一条，多次重启后 user_roles 里每个用户堆了十几份相同授权。
     * 旧用例只 mock 了 mapper 返回值，看不到 SQL 长什么样，所以没拦住——这里直接断言生成的 SQL。
     */
    @Test
    void shouldBuildIsNullPredicateForGlobalAssignment() {
        when(roleMapper.selectById(1)).thenReturn(role("DEVELOPER"));
        when(userRoleMapper.selectCount(any())).thenReturn(0L);
        AssignRoleRequest request = new AssignRoleRequest();
        request.setUserId(2L);
        request.setRoleId(1);
        request.setScopeType("GLOBAL");

        service().assignRole(request);

        org.mockito.ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.Wrapper<UserRole>> captor =
                org.mockito.ArgumentCaptor.forClass(com.baomidou.mybatisplus.core.conditions.Wrapper.class);
        verify(userRoleMapper).selectCount(captor.capture());
        String sql = captor.getValue().getSqlSegment();
        assertThat(sql).containsIgnoringCase("scope_id IS NULL");
        verify(userRoleMapper).insert(any());
    }

    @Test
    void shouldMatchScopeIdWhenAssigningScopedRole() {
        when(roleMapper.selectById(1)).thenReturn(role("DEVELOPER"));
        when(userRoleMapper.selectCount(any())).thenReturn(0L);
        AssignRoleRequest request = new AssignRoleRequest();
        request.setUserId(2L);
        request.setRoleId(1);
        request.setScopeType("TEAM");
        request.setScopeId(7L);

        service().assignRole(request);

        org.mockito.ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.Wrapper<UserRole>> captor =
                org.mockito.ArgumentCaptor.forClass(com.baomidou.mybatisplus.core.conditions.Wrapper.class);
        verify(userRoleMapper).selectCount(captor.capture());
        String sql = captor.getValue().getSqlSegment();
        assertThat(sql).containsIgnoringCase("scope_id =");
        assertThat(sql).doesNotContainIgnoringCase("scope_id IS NULL");
    }

    // ==================== 请求级缓存（v2.22.11，BUG-167） ====================

    /**
     * `@Permission` 切面与业务代码在同一个请求里问的是同一件事，`hasPermission` 每次要 2 条 SQL
     * （角色 + 权限）。缓存挂在请求上，所以这里必须自己造一个请求边界。
     */
    @Test
    void sameRequestShouldQueryPermissionOnlyOnce() {
        RequestContextHolder.setRequestAttributes(
                new ServletRequestAttributes(new MockHttpServletRequest()));
        try {
            when(userRoleMapper.findByUser(2L)).thenReturn(List.of());

            boolean first = service().hasPermission(2L, "team.manage", "TEAM", 3L);
            boolean second = service().hasPermission(2L, "team.manage", "TEAM", 3L);

            assertThat(first).isEqualTo(second).isFalse();
            verify(userRoleMapper, times(1)).findByUser(2L);
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    void permissionAnswerShouldBeInvalidatedAfterGrant() {
        RequestContextHolder.setRequestAttributes(
                new ServletRequestAttributes(new MockHttpServletRequest()));
        try {
            when(userRoleMapper.findByUser(2L)).thenReturn(List.of());
            assertThat(service().hasPermission(2L, "team.manage", "TEAM", 3L)).isFalse();
            verify(userRoleMapper, times(1)).findByUser(2L);

            // 同一个请求里"先授权、再判定"：写入路径必须让缓存失效，否则读到的是旧答案
            RoleService svc = service();
            when(roleMapper.selectById(1)).thenReturn(role("DEVELOPER"));
            when(userRoleMapper.selectCount(any())).thenReturn(0L);
            AssignRoleRequest request = new AssignRoleRequest();
            request.setUserId(2L);
            request.setRoleId(1);
            request.setScopeType("GLOBAL");
            svc.assignRole(request);

            svc.hasPermission(2L, "team.manage", "TEAM", 3L);
            verify(userRoleMapper, times(2)).findByUser(2L);
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    void batchPermissionSetShouldBeCachedPerRequest() {
        RequestContextHolder.setRequestAttributes(
                new ServletRequestAttributes(new MockHttpServletRequest()));
        try {
            when(permissionMapper.findUserIdsWithGlobalPermission(any(), any()))
                    .thenReturn(List.of(2L));
            when(userRoleMapper.findUserIdsByRoleCode(any(), any())).thenReturn(List.of());

            service().usersWithPermission(List.of(2L, 3L), "team.manage");
            service().usersWithPermission(List.of(3L, 2L), "team.manage"); // 换个顺序，同一个问题

            // 批量判定以前在 `usersWithPermissionInScope` 里被每个团队各调一次（BUG-166）
            verify(permissionMapper, times(1)).findUserIdsWithGlobalPermission(any(), any());
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    private RoleService service() {
        return new RoleService(roleMapper, permissionMapper, rolePermissionMapper, userRoleMapper);
    }

    private Role role(String code) {
        Role role = new Role();
        role.setId(1);
        role.setName(code);
        role.setCode(code);
        role.setIsSystem(1);
        return role;
    }

    private UserRole userRole(Long userId, String scopeType, Long scopeId) {
        UserRole userRole = new UserRole();
        userRole.setUserId(userId);
        userRole.setRoleId(1);
        userRole.setScopeType(scopeType);
        userRole.setScopeId(scopeId);
        return userRole;
    }

    private Permission permission(String code) {
        Permission permission = new Permission();
        permission.setId(1);
        permission.setCode(code);
        permission.setName(code);
        return permission;
    }
}
