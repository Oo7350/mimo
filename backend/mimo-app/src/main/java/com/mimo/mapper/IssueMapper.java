package com.mimo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mimo.entity.Issue;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import java.time.LocalDate;
import java.util.List;

@Mapper
public interface IssueMapper extends BaseMapper<Issue> {

    // 提交验收与移动必须先锁同一张卡，避免在检查最新验收后又插入新一轮。
    @Select("SELECT * FROM issues WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    Issue lockForTransition(@Param("id") Long id);

    /**
     * 取项目下所有有计划起止日期的 issue（甘特图用）
     */
    @Select("""
        SELECT * FROM issues
        WHERE project_id = #{projectId}
          AND plan_start_date IS NOT NULL
          AND plan_end_date   IS NOT NULL
          AND deleted = 0
        ORDER BY plan_start_date ASC, id ASC
    """)
    List<Issue> selectGanttByProject(Long projectId);

    /**
     * Include soft-deleted rows because uk_issue_key still reserves their keys.
     *
     * <p>v2.22.14 起不再是取号的主路径（见 {@link #bumpIssueSeq}）：20 并发下 MAX+1 会让所有
     * 请求算出同一个候选号，一起往 {@code uk_issue_key} 上插，重复键检查互等成死锁（BUG-173）。
     * 留着它是因为排查历史编号、以及序列表被手工改坏时可以对着它校准。
     */
    @Select("""
        SELECT COALESCE(MAX(CAST(SUBSTRING(issue_key, CHAR_LENGTH(#{prefix}) + 1) AS UNSIGNED)), 0)
        FROM issues
        WHERE project_id = #{projectId}
          AND issue_key LIKE CONCAT(#{prefix}, '%')
    """)
    Integer selectMaxIssueKeySequence(Long projectId, String prefix);

    /**
     * 原子取号：把 {@code issue_key_sequences} 里那一行 +1，并把新值塞进会话变量
     * {@code LAST_INSERT_ID()}，随后用 {@link #selectLastInsertId()} 取回。
     *
     * <p>为什么用这个写法：MySQL 8 的 INSERT 不支持 RETURNING，而"UPDATE 再 SELECT"要三次往返、
     * 还得处理"行不存在"。{@code INSERT ... ON DUPLICATE KEY UPDATE} 一条语句同时覆盖
     * "第一次取号"和"以后每次 +1"，{@code LAST_INSERT_ID(expr)} 是会话级的、绑在连接上，
     * 所以只要在同一个事务里取回就一定是这次的值（{@code IssueService#create} 是 {@code @Transactional}）。
     *
     * <p>行锁只锁这一行，而且是"同一行串行"，不涉及间隙锁互等 —— 这正是它比 MAX+1 稳的地方。
     */
    @Insert("""
        INSERT INTO issue_key_sequences (project_id, prefix, next_seq)
        VALUES (#{projectId}, #{prefix}, LAST_INSERT_ID(1))
        ON DUPLICATE KEY UPDATE next_seq = LAST_INSERT_ID(next_seq + 1)
    """)
    int bumpIssueSeq(@Param("projectId") Long projectId, @Param("prefix") String prefix);

    /** 取回同一次连接上最近一次 {@code LAST_INSERT_ID(expr)} 的结果（本次分配到的序号）。 */
    @Select("SELECT LAST_INSERT_ID()")
    Integer selectLastInsertId();

    /**
     * 把"这个项目的第一行序列"提前建出来（{@code next_seq = 0} 表示一个号还没用）。
     *
     * <p>为什么要有这一步（BUG-178，也是在探针里量出来的）：{@link #bumpIssueSeq} 在**行不存在**时
     * 是一条 INSERT，而一群并发请求同时插同一个"还不存在的唯一键"时，InnoDB 会拿间隙锁互等成死锁。
     * 先建行（{@code INSERT IGNORE}，竞争只发生在项目刚建好那一瞬、且是真幂等的）之后，
     * 取号就退化成纯粹的"同一行串行 UPDATE"，不再有间隙锁互等。
     *
     * <p>建项目时调用它就够了；SQL 直接灌进来的项目（种子/压测数据）没有这一步，
     * 由 {@code ConcurrentWriteRetry} 在事务外重试兜住。
     */
    @Insert("""
        INSERT IGNORE INTO issue_key_sequences (project_id, prefix, next_seq)
        VALUES (#{projectId}, #{prefix}, 0)
    """)
    int initIssueSeq(@Param("projectId") Long projectId, @Param("prefix") String prefix);

    /**
     * 给"插进第 fromIndex 位"腾地方：目标列里排在这一位及之后的卡全部 +1。
     *
     * <p>v2.22.14 之前服务端把前端给的 {@code sortOrder} 原样写库、不挪别人，于是
     * 「拖到最上面」会让这张卡和新位置上的那张**共用同一个排序位**，而列内排序是稳定的
     * （{@code BoardService#buildBoard} 只按 sortOrder 排），并列时谁在前由取出来的顺序决定 ——
     * 用户看到的是"拖到顶上但还是排在原来那张下面"。这是界面在撒谎，只是平时没人盯着两行的顺序看。
     *
     * <p>排除自己：同列内从 3 挪到 0 时，不该先把自己也 +1 再覆盖。
     */
    @Update("""
        UPDATE issues
        SET sort_order = sort_order + 1
        WHERE column_id = #{columnId}
          AND sort_order >= #{fromIndex}
          AND id <> #{excludeId}
          AND deleted = 0
    """)
    int shiftSortOrdersFrom(@Param("columnId") Long columnId,
                            @Param("fromIndex") Integer fromIndex,
                            @Param("excludeId") Long excludeId);

    // ═══════════════════════════════════════════════════════════════════
    // 项目成员闭环用（v2.22.35）：「他要离开这个项目，手上还有多少活」
    // 判据和看板一致：没进「已完成/终态列」的都算没做完（终态列由 is_terminal 标记）。
    // 一次 group by 拿整个项目，别对每个成员查一遍（v2.22.4 那轮把这类 N+1 都收掉了）。
    // ═══════════════════════════════════════════════════════════════════
    @Select("""
        SELECT i.assignee_id AS user_id, COUNT(*) AS cnt
        FROM issues i
        LEFT JOIN board_columns c ON c.id = i.column_id
        WHERE i.project_id = #{projectId}
          AND i.deleted = 0
          AND i.assignee_id IS NOT NULL
          AND (c.is_terminal IS NULL OR c.is_terminal = 0)
        GROUP BY i.assignee_id
    """)
    java.util.List<java.util.Map<String, Object>> countOpenByAssignees(@Param("projectId") Long projectId);

    @Select("""
        SELECT COUNT(*)
        FROM issues i
        LEFT JOIN board_columns c ON c.id = i.column_id
        WHERE i.project_id = #{projectId}
          AND i.deleted = 0
          AND i.assignee_id = #{userId}
          AND (c.is_terminal IS NULL OR c.is_terminal = 0)
    """)
    Long countOpenByAssignee(@Param("projectId") Long projectId, @Param("userId") Long userId);

    // ═══════════════════════════════════════════════════════════════════
    // 迭代收场用（v2.22.40 / BUG-234）：一个迭代里"做完/没做完"各几个。
    //
    // 判据与本文件其余几处**完全一致**：不在终态列 = 没做完。
    // 注意这套 SQL 依赖 `board_columns.is_terminal` **有值** —— 模板建的项目列曾经
    // 全是 NULL（BUG-235），于是「已完成」列上的卡会被算成没做完。
    // 根因两处都已修：V35 迁移回填 + 建列时写字段；`BoardColumnRules` 的列名兜底
    // 只留给"别处刚插进来、还没来得及写字段的新行"。
    // ═══════════════════════════════════════════════════════════════════
    @Select("""
        SELECT i.id
        FROM issues i
        LEFT JOIN board_columns c ON c.id = i.column_id
        WHERE i.deleted = 0
          AND i.sprint_id = #{sprintId}
          AND (c.is_terminal IS NULL OR c.is_terminal = 0)
        ORDER BY i.id
    """)
    java.util.List<Long> openIssueIdsOfSprint(@Param("sprintId") Long sprintId);

    @Select("""
        SELECT COUNT(*)
        FROM issues i
        LEFT JOIN board_columns c ON c.id = i.column_id
        WHERE i.deleted = 0
          AND i.sprint_id = #{sprintId}
          AND c.is_terminal = 1
    """)
    int countDoneIssuesOfSprint(@Param("sprintId") Long sprintId);

    // ═══════════════════════════════════════════════════════════════════
    // 账号生命周期用（v2.22.38）：这个人**在所有项目里**还有多少活。
    // 判据与上面同源（没进终态列 = 没做完），只是不再限定项目 —— 删账号是全局动作。
    // ═══════════════════════════════════════════════════════════════════
    @Select("""
        SELECT COUNT(*)
        FROM issues i
        LEFT JOIN board_columns c ON c.id = i.column_id
        WHERE i.deleted = 0
          AND i.assignee_id = #{userId}
          AND (c.is_terminal IS NULL OR c.is_terminal = 0)
    """)
    Long countOpenByAssigneeGlobal(@Param("userId") Long userId);

    /** 他名下**有未完成工作项**的项目 id 集合（交接时要知道把接手人加进哪些项目）。 */
    @Select("""
        SELECT DISTINCT i.project_id
        FROM issues i
        LEFT JOIN board_columns c ON c.id = i.column_id
        WHERE i.deleted = 0
          AND i.assignee_id = #{userId}
          AND (c.is_terminal IS NULL OR c.is_terminal = 0)
    """)
    List<Long> openProjectIdsOfAssignee(@Param("userId") Long userId);

    /** 把他在**所有项目里**未完成的工作项**转给另一个人**（离职交接，返回改了行数）。 */
    @Update("""
        UPDATE issues i
        LEFT JOIN board_columns c ON c.id = i.column_id
        SET i.assignee_id = #{toUserId}
        WHERE i.deleted = 0
          AND i.assignee_id = #{fromUserId}
          AND (c.is_terminal IS NULL OR c.is_terminal = 0)
    """)
    int reassignOpenIssuesGlobal(@Param("fromUserId") Long fromUserId,
                                 @Param("toUserId") Long toUserId);

    /** 把他在**所有项目里**未完成的工作项改成「未指派」（删除账号时用，返回改了行数）。 */
    @Update("""
        UPDATE issues i
        LEFT JOIN board_columns c ON c.id = i.column_id
        SET i.assignee_id = NULL
        WHERE i.deleted = 0
          AND i.assignee_id = #{userId}
          AND (c.is_terminal IS NULL OR c.is_terminal = 0)
    """)
    int clearAssigneeOfOpenIssuesGlobal(@Param("userId") Long userId);

    /** 把某人在这项目里未完成的工作项改成「未指派」（移除成员时用，返回改了行数）。 */
    @Update("""
        UPDATE issues i
        LEFT JOIN board_columns c ON c.id = i.column_id
        SET i.assignee_id = NULL
        WHERE i.project_id = #{projectId}
          AND i.deleted = 0
          AND i.assignee_id = #{userId}
          AND (c.is_terminal IS NULL OR c.is_terminal = 0)
    """)
    int clearAssigneeOfOpenIssues(@Param("projectId") Long projectId, @Param("userId") Long userId);
}
