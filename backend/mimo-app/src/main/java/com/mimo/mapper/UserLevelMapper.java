package com.mimo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mimo.entity.UserLevel;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface UserLevelMapper extends BaseMapper<UserLevel> {
    // 仅用于同一事务内刚生成的用户 ID。旧 V5 可能在用户出现前已为该 ID 预填了等级。
    @Insert("""
            INSERT INTO user_levels (user_id, level, level_name, badge_color)
            VALUES (#{userId}, 1, 'L1', '#909399')
            ON DUPLICATE KEY UPDATE level=1, level_name='L1', badge_color='#909399',
                                    badge_icon=NULL, updated_by=NULL
            """)
    void initializeNewUser(@Param("userId") Long userId);
}
