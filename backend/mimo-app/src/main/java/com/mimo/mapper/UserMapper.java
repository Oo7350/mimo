package com.mimo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mimo.entity.User;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserMapper extends BaseMapper<User> {

    /*
     * 「墓碑」计数（v2.22.38）：`@TableLogic` 让 BaseMapper 的所有查询都看不见 deleted = 1 的行，
     * 但唯一键 `uk_username` / `uk_email` **照旧占着**。注册时若只查"活人"，用户会看到
     * "用户名已存在"却怎么也搜不到这个人 —— 那就成了界面撒谎。所以单独查一次。
     */

    @Select("SELECT COUNT(*) FROM users WHERE username = #{username} AND deleted = 1")
    int countDeletedByUsername(@Param("username") String username);

    @Select("SELECT COUNT(*) FROM users WHERE email = #{email} AND deleted = 1")
    int countDeletedByEmail(@Param("email") String email);

    /** 这个 id 上有没有一条逻辑删除的墓碑（用来区分"已删除"和"压根不存在"） */
    @Select("SELECT COUNT(*) FROM users WHERE id = #{id} AND deleted = 1")
    int countDeletedById(@Param("id") Long id);

    /**
     * 清掉这个人的 RBAC 授权（{@code user_roles}）。
     *
     * <p>为什么要清（v2.22.38）：`users.id` 是自增的，删除只是逻辑删除 —— 万一日后有人
     * 物理清理、id 被复用，新账号会**直接继承**前一个人的角色授权。这类"权限跟着 id 走"
     * 的残留最难查，所以在删除动作里一次性清掉，不留"看运气的正确性"。
     */
    @Delete("DELETE FROM user_roles WHERE user_id = #{userId}")
    int deleteUserRoles(@Param("userId") Long userId);
}
