package com.mimo.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * AI 每日用量的读写（v2.22.15）。
 *
 * <p>为什么不用「AiService 里的一个 Map」：见迁移 `V31` 的注释 —— 两个实例会各算一份，
 * 用户实际额度翻倍，而界面上「剩余次数」还随"问到哪个实例"变，重启后清零。
 *
 * <p>为什么 +1 用一条 `INSERT ... ON DUPLICATE KEY UPDATE`：两台机器同时 +1 时，
 * 由 `uk_ai_usage_user_date` 决定只有一个插入者，另一个走更新分支，
 * 不会出现"各自读到旧值再回写"的丢更新。
 *
 * <p>v2.22.19 起"够不够"和"+1"合成同一条语句（{@link #reserveOne}）：
 * 原来那版 `usedToday() + addOne()` 在只剩 1 次时能被 N 个并发一起过。
 * 单独的 `addOne` 已删除——加额度只能走 {@link #reserveOne}，免得又长出第二条路。
 */
@Mapper
public interface AiUsageMapper {

    /**
     * 原子地占一次额度：占到返回 1（新插入）或 2（更新且真的变了），没占到返回 0。
     *
     * <p>为什么把"够不够"塞进这一条语句（v2.22.19）：原来是「先 {@link #usedToday} 再
     * {@link #addOne}」两趟，中间那一瞬所有并发请求读到的是同一个旧值——只剩 1 次额度时，
     * 20 个并发请求能一起把 20 次拿走，硬上限形同虚设。现在判断与 +1 在同一条语句里，
     * 由 `uk_ai_usage_user_date` 那一行的行锁串行化，谁先到谁占。
     *
     * <p>`IF(used &lt; limit, used + 1, used)` 走不到 +1 时 MySQL 认为"没有实际变更"，
     * 受影响行数是 0 —— 正好用来表示"没占到"。
     */
    @Insert("""
            INSERT INTO ai_usage_daily (user_id, usage_date, used)
            VALUES (#{userId}, CURRENT_DATE, 1)
            ON DUPLICATE KEY UPDATE used = IF(used < #{limit}, used + 1, used)
            """)
    int reserveOne(@Param("userId") Long userId, @Param("limit") int limit);

    /** 还回去（本次调用失败时用）：不会把 used 减成负数 */
    @Update("""
            UPDATE ai_usage_daily SET used = used - 1
            WHERE user_id = #{userId} AND usage_date = CURRENT_DATE AND used > 0
            """)
    int releaseOne(@Param("userId") Long userId);

    /** 今天已经用了几次（没有行就是 0） */
    @Select("""
            SELECT COALESCE(MAX(used), 0)
            FROM ai_usage_daily
            WHERE user_id = #{userId} AND usage_date = CURRENT_DATE
            """)
    int usedToday(@Param("userId") Long userId);
}
