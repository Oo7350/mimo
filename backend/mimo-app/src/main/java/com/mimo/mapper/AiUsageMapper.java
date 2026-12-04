package com.mimo.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * AI 每日用量的读写（v2.22.15）。
 *
 * <p>为什么不用「AiService 里的一个 Map」：见迁移 `V31` 的注释 —— 两个实例会各算一份，
 * 用户实际额度翻倍，而界面上「剩余次数」还随"问到哪个实例"变，重启后清零。
 *
 * <p>为什么 +1 用一条 `INSERT ... ON DUPLICATE KEY UPDATE`：两台机器同时 +1 时，
 * 由 `uk_ai_usage_user_date` 决定只有一个插入者，另一个走更新分支，
 * 不会出现"各自读到旧值再回写"的丢更新。
 */
@Mapper
public interface AiUsageMapper {

    /** 当天用量 +1（当天第一次用会插入这一行） */
    @Insert("""
            INSERT INTO ai_usage_daily (user_id, usage_date, used)
            VALUES (#{userId}, CURRENT_DATE, 1)
            ON DUPLICATE KEY UPDATE used = used + 1
            """)
    int addOne(@Param("userId") Long userId);

    /** 今天已经用了几次（没有行就是 0） */
    @Select("""
            SELECT COALESCE(MAX(used), 0)
            FROM ai_usage_daily
            WHERE user_id = #{userId} AND usage_date = CURRENT_DATE
            """)
    int usedToday(@Param("userId") Long userId);
}
