package com.mimo.mapper;

import com.mimo.entity.Issue;
import com.mimo.entity.BoardColumn;
import com.mimo.entity.Project;
import com.mimo.entity.Sprint;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 回收站的取数与还原（v2.22.41）。
 *
 * <p><b>为什么要单独一个 Mapper 写裸 SQL</b>：`@TableLogic` 让 BaseMapper 的所有查询都自带
 * `deleted = 0`，所以"墓碑行"用实体查询**根本拿不到**。这跟 v2.22.38 里
 * `UserMapper.countDeletedBy*` 是同一个理由。
 *
 * <p>三件事各自成组：① 列出墓碑（带范围过滤与模糊查询）；② 数墓碑（入口上的角标）；
 * ③ 还原 / 彻底删除（后者是**真物理删除**，只在用户明确点"彻底删除"时才走）。
 */
@Mapper
public interface RecycleBinMapper {

    // ═══════════════════ ① 列表：项目 ═══════════════════

    @Select("""
        <script>
        SELECT * FROM projects WHERE deleted = 1
        <if test="!all">
          AND (
            owner_id = #{me}
            <if test="teamIds != null and teamIds.size() > 0">
              OR team_id IN
              <foreach collection="teamIds" item="t" open="(" separator="," close=")">#{t}</foreach>
            </if>
          )
        </if>
        <if test="keyword != null and keyword != ''">
          AND (name LIKE CONCAT('%', #{keyword}, '%') OR `key` LIKE CONCAT('%', #{keyword}, '%'))
        </if>
        ORDER BY deleted_at DESC, id DESC
        LIMIT #{limit} OFFSET #{offset}
        </script>
        """)
    List<Project> selectDeletedProjects(@Param("all") boolean all,
                                        @Param("me") Long me,
                                        @Param("teamIds") List<Long> teamIds,
                                        @Param("keyword") String keyword,
                                        @Param("limit") int limit,
                                        @Param("offset") int offset);

    @Select("""
        <script>
        SELECT COUNT(*) FROM projects WHERE deleted = 1
        <if test="!all">
          AND (
            owner_id = #{me}
            <if test="teamIds != null and teamIds.size() > 0">
              OR team_id IN
              <foreach collection="teamIds" item="t" open="(" separator="," close=")">#{t}</foreach>
            </if>
          )
        </if>
        <if test="keyword != null and keyword != ''">
          AND (name LIKE CONCAT('%', #{keyword}, '%') OR `key` LIKE CONCAT('%', #{keyword}, '%'))
        </if>
        </script>
        """)
    long countDeletedProjects(@Param("all") boolean all,
                              @Param("me") Long me,
                              @Param("teamIds") List<Long> teamIds,
                              @Param("keyword") String keyword);

    // ═══════════════════ ② 列表：迭代 ═══════════════════

    @Select("""
        <script>
        SELECT s.* FROM sprints s
        JOIN projects p ON p.id = s.project_id AND p.deleted = 0
        WHERE s.deleted = 1
        <if test="!all">
          AND (
            p.owner_id = #{me}
            <if test="teamIds != null and teamIds.size() > 0">
              OR p.team_id IN
              <foreach collection="teamIds" item="t" open="(" separator="," close=")">#{t}</foreach>
            </if>
          )
        </if>
        <if test="keyword != null and keyword != ''">
          AND s.name LIKE CONCAT('%', #{keyword}, '%')
        </if>
        ORDER BY s.deleted_at DESC, s.id DESC
        LIMIT #{limit} OFFSET #{offset}
        </script>
        """)
    List<Sprint> selectDeletedSprints(@Param("all") boolean all,
                                      @Param("me") Long me,
                                      @Param("teamIds") List<Long> teamIds,
                                      @Param("keyword") String keyword,
                                      @Param("limit") int limit,
                                      @Param("offset") int offset);

    @Select("""
        <script>
        SELECT COUNT(*) FROM sprints s
        JOIN projects p ON p.id = s.project_id AND p.deleted = 0
        WHERE s.deleted = 1
        <if test="!all">
          AND (
            p.owner_id = #{me}
            <if test="teamIds != null and teamIds.size() > 0">
              OR p.team_id IN
              <foreach collection="teamIds" item="t" open="(" separator="," close=")">#{t}</foreach>
            </if>
          )
        </if>
        <if test="keyword != null and keyword != ''">
          AND s.name LIKE CONCAT('%', #{keyword}, '%')
        </if>
        </script>
        """)
    long countDeletedSprints(@Param("all") boolean all,
                             @Param("me") Long me,
                             @Param("teamIds") List<Long> teamIds,
                             @Param("keyword") String keyword);

    // ═══════════════════ ③ 列表：工作项 ═══════════════════

    @Select("""
        <script>
        SELECT i.* FROM issues i
        JOIN projects p ON p.id = i.project_id AND p.deleted = 0
        WHERE i.deleted = 1
        <if test="!all">
          AND (
            p.owner_id = #{me}
            <if test="teamIds != null and teamIds.size() > 0">
              OR p.team_id IN
              <foreach collection="teamIds" item="t" open="(" separator="," close=")">#{t}</foreach>
            </if>
          )
        </if>
        <if test="keyword != null and keyword != ''">
          AND (i.title LIKE CONCAT('%', #{keyword}, '%') OR i.issue_key LIKE CONCAT('%', #{keyword}, '%'))
        </if>
        ORDER BY i.deleted_at DESC, i.id DESC
        LIMIT #{limit} OFFSET #{offset}
        </script>
        """)
    List<Issue> selectDeletedIssues(@Param("all") boolean all,
                                    @Param("me") Long me,
                                    @Param("teamIds") List<Long> teamIds,
                                    @Param("keyword") String keyword,
                                    @Param("limit") int limit,
                                    @Param("offset") int offset);

    @Select("""
        <script>
        SELECT COUNT(*) FROM issues i
        JOIN projects p ON p.id = i.project_id AND p.deleted = 0
        WHERE i.deleted = 1
        <if test="!all">
          AND (
            p.owner_id = #{me}
            <if test="teamIds != null and teamIds.size() > 0">
              OR p.team_id IN
              <foreach collection="teamIds" item="t" open="(" separator="," close=")">#{t}</foreach>
            </if>
          )
        </if>
        <if test="keyword != null and keyword != ''">
          AND (i.title LIKE CONCAT('%', #{keyword}, '%') OR i.issue_key LIKE CONCAT('%', #{keyword}, '%'))
        </if>
        </script>
        """)
    long countDeletedIssues(@Param("all") boolean all,
                            @Param("me") Long me,
                            @Param("teamIds") List<Long> teamIds,
                            @Param("keyword") String keyword);

    // ═══════════════════ ③b 过期的墓碑（保留期策略用，v2.22.42） ═══════════════════

    /*
     * 只捞"父级还活着"的那些：项目名下的迭代/工作项会跟着项目一起被清，
     * 单独把它们列进清理计划就是重复计数（台账上的条数会虚高）。
     */

    @Select("""
        SELECT * FROM projects
        WHERE deleted = 1 AND deleted_at IS NOT NULL AND deleted_at <= #{before}
        ORDER BY deleted_at ASC, id ASC LIMIT #{limit}
        """)
    List<Project> selectExpiredProjects(@Param("before") LocalDateTime before, @Param("limit") int limit);

    @Select("""
        SELECT s.* FROM sprints s
        JOIN projects p ON p.id = s.project_id AND p.deleted = 0
        WHERE s.deleted = 1 AND s.deleted_at IS NOT NULL AND s.deleted_at <= #{before}
        ORDER BY s.deleted_at ASC, s.id ASC LIMIT #{limit}
        """)
    List<Sprint> selectExpiredSprints(@Param("before") LocalDateTime before, @Param("limit") int limit);

    @Select("""
        SELECT i.* FROM issues i
        JOIN projects p ON p.id = i.project_id AND p.deleted = 0
        WHERE i.deleted = 1 AND i.deleted_at IS NOT NULL AND i.deleted_at <= #{before}
        ORDER BY i.deleted_at ASC, i.id ASC LIMIT #{limit}
        """)
    List<Issue> selectExpiredIssues(@Param("before") LocalDateTime before, @Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM projects WHERE deleted = 1 AND deleted_at IS NOT NULL AND deleted_at <= #{before}")
    long countExpiredProjects(@Param("before") LocalDateTime before);

    @Select("""
        SELECT COUNT(*) FROM sprints s
        JOIN projects p ON p.id = s.project_id AND p.deleted = 0
        WHERE s.deleted = 1 AND s.deleted_at IS NOT NULL AND s.deleted_at <= #{before}
        """)
    long countExpiredSprints(@Param("before") LocalDateTime before);

    @Select("""
        SELECT COUNT(*) FROM issues i
        JOIN projects p ON p.id = i.project_id AND p.deleted = 0
        WHERE i.deleted = 1 AND i.deleted_at IS NOT NULL AND i.deleted_at <= #{before}
        """)
    long countExpiredIssues(@Param("before") LocalDateTime before);

    // ═══════════════════ ④ 单条墓碑（不看范围，范围由 Service 判） ═══════════════════

    @Select("SELECT * FROM projects WHERE id = #{id} AND deleted = 1")
    Project selectDeletedProject(@Param("id") Long id);

    @Select("SELECT * FROM sprints WHERE id = #{id} AND deleted = 1")
    Sprint selectDeletedSprint(@Param("id") Long id);

    @Select("SELECT * FROM issues WHERE id = #{id} AND deleted = 1 FOR UPDATE")
    Issue selectDeletedIssue(@Param("id") Long id);

    // ═══════════════════ ⑤ 还原 ═══════════════════

    @Update("UPDATE projects SET deleted = 0, deleted_at = NULL, deleted_by = NULL WHERE id = #{id} AND deleted = 1")
    int restoreProjectRow(@Param("id") Long id);

    @Select("SELECT id FROM sprints WHERE project_id = #{projectId} AND deleted = 0 "
            + "AND (status = 'ACTIVE' OR is_active = 1) LIMIT 1 FOR UPDATE")
    Long currentSprintId(@Param("projectId") Long projectId);

    @Update("UPDATE sprints SET deleted = 0, deleted_at = NULL, deleted_by = NULL WHERE id = #{id} AND deleted = 1")
    int restoreSprintRow(@Param("id") Long id);

    // 提交时用当前读锁住落点。预览只是建议，不能替代提交时的检查。
    @Select("<script>SELECT id, name, is_terminal FROM board_columns WHERE project_id = #{projectId} "
            + "ORDER BY sort_order, id <if test='lock'>FOR UPDATE</if></script>")
    List<BoardColumn> restoreColumns(@Param("projectId") Long projectId, @Param("lock") boolean lock);

    @Select("<script>SELECT id, deleted FROM sprints WHERE project_id = #{projectId} AND id = #{id} "
            + "<if test='lock'>FOR UPDATE</if></script>")
    Sprint restoreSprintTarget(@Param("projectId") Long projectId, @Param("id") Long id, @Param("lock") boolean lock);

    @Update("UPDATE issues SET deleted = 0, deleted_at = NULL, deleted_by = NULL, "
            + "column_id = #{columnId}, sprint_id = #{sprintId}, status = #{status}, "
            + "in_progress_started_at = #{inProgressStartedAt}, in_progress_seconds = #{inProgressSeconds} "
            + "WHERE id = #{id} AND deleted = 1 AND deleted_at <=> #{deletedAt}")
    int restoreIssueRow(Issue issue);

    /**
     * 把"删项目那一刻一起被带走"的工作项与原迭代还原回来。
     *
     * <p>判据是 **同一个删除时间戳 + 同一个操作人**：删项目时给子行盖的是同一个 `now` 值，
     * 所以这样能精确还原"那次删除带走的"，而**不会**把用户早先单独删掉的卡一起复活。
     * 老数据的 `deleted_at` 可能是 NULL（v2.22.19 之前），那种只能按 `deleted_by` 兜底，
     * Service 里对 NULL 的情况单独走一条路。
     */
    @Update("""
        UPDATE issues SET deleted = 0, deleted_at = NULL, deleted_by = NULL
        WHERE project_id = #{projectId} AND deleted = 1
          AND deleted_by = #{deletedBy} AND deleted_at = #{deletedAt}
        """)
    int restoreIssuesStamped(@Param("projectId") Long projectId,
                             @Param("deletedBy") Long deletedBy,
                             @Param("deletedAt") LocalDateTime deletedAt);

    @Update("""
        UPDATE sprints SET deleted = 0, deleted_at = NULL, deleted_by = NULL, is_active = 0
        WHERE project_id = #{projectId} AND deleted = 1
          AND deleted_by = #{deletedBy} AND deleted_at = #{deletedAt}
        """)
    int restoreSprintsStamped(@Param("projectId") Long projectId,
                              @Param("deletedBy") Long deletedBy,
                              @Param("deletedAt") LocalDateTime deletedAt);

    /** 兜底：没有删除时间的老墓碑，按操作人还原（宁可多还原，也不让用户以为数据没了）。 */
    @Update("""
        UPDATE issues SET deleted = 0, deleted_at = NULL, deleted_by = NULL
        WHERE project_id = #{projectId} AND deleted = 1 AND deleted_at IS NULL
        """)
    int restoreLegacyIssues(@Param("projectId") Long projectId);

    @Update("""
        UPDATE sprints SET deleted = 0, deleted_at = NULL, deleted_by = NULL, is_active = 0
        WHERE project_id = #{projectId} AND deleted = 1 AND deleted_at IS NULL
        """)
    int restoreLegacySprints(@Param("projectId") Long projectId);

    // ═══════════════════ ⑤b 票据：彻底删除前要按 issueId 清文件 / 恢复后要说清带回了多少 ═══════════════════

    /**
     * 项目名下**所有**工作项的 id（含墓碑）。
     *
     * <p>为什么要有：彻底删除项目时，磁盘上的附件文件是按 issueId 找的 ——
     * 以前这个循环里只按表删行，文件留在 `uploads/` 里越攒越多（BUG-246）。
     * 必须在删行**之前**把 id 取出来。
     */
    @Select("SELECT id FROM issues WHERE project_id = #{projectId}")
    List<Long> issueIdsOfProject(@Param("projectId") Long projectId);

    /**
     * 这张卡名下"跟着它一起回来"的从属记录条数（评论 / 附件 / 版本 / 变更申请 / 验收 / 标签 / 工时）。
     *
     * <p>恢复时用它把话说清：不是"恢复了一张卡"，而是"连同 N 条记录一起回来" ——
     * 数字得是真数，不能编。
     */
    @Select("""
        SELECT (SELECT COUNT(*) FROM comments WHERE issue_id = #{issueId})
             + (SELECT COUNT(*) FROM attachments WHERE issue_id = #{issueId})
             + (SELECT COUNT(*) FROM issue_versions WHERE issue_id = #{issueId})
             + (SELECT COUNT(*) FROM issue_change_requests WHERE issue_id = #{issueId})
             + (SELECT COUNT(*) FROM issue_reviews WHERE issue_id = #{issueId})
             + (SELECT COUNT(*) FROM issue_labels WHERE issue_id = #{issueId})
             + (SELECT COUNT(*) FROM work_logs WHERE issue_id = #{issueId})
        """)
    int relatedRecordsOfIssue(@Param("issueId") Long issueId);

    /** 项目名下所有工作项的从属记录条数（含墓碑，口径同上）。 */
    @Select("""
        SELECT (SELECT COUNT(*) FROM comments WHERE issue_id IN (SELECT id FROM issues WHERE project_id = #{projectId}))
             + (SELECT COUNT(*) FROM attachments WHERE issue_id IN (SELECT id FROM issues WHERE project_id = #{projectId}))
             + (SELECT COUNT(*) FROM issue_versions WHERE issue_id IN (SELECT id FROM issues WHERE project_id = #{projectId}))
             + (SELECT COUNT(*) FROM issue_change_requests WHERE issue_id IN (SELECT id FROM issues WHERE project_id = #{projectId}))
             + (SELECT COUNT(*) FROM issue_reviews WHERE issue_id IN (SELECT id FROM issues WHERE project_id = #{projectId}))
             + (SELECT COUNT(*) FROM issue_labels WHERE issue_id IN (SELECT id FROM issues WHERE project_id = #{projectId}))
             + (SELECT COUNT(*) FROM work_logs WHERE issue_id IN (SELECT id FROM issues WHERE project_id = #{projectId}))
        """)
    int relatedRecordsOfProject(@Param("projectId") Long projectId);

    // ═══════════════════ ⑥ 彻底删除（真物理删除） ═══════════════════

    @Delete("DELETE FROM issues WHERE project_id = #{projectId}")
    int hardDeleteIssuesOfProject(@Param("projectId") Long projectId);

    @Delete("DELETE FROM sprints WHERE project_id = #{projectId}")
    int hardDeleteSprintsOfProject(@Param("projectId") Long projectId);

    @Delete("DELETE FROM board_columns WHERE project_id = #{projectId}")
    int hardDeleteColumns(@Param("projectId") Long projectId);

    @Delete("DELETE FROM project_members WHERE project_id = #{projectId}")
    int hardDeleteMembers(@Param("projectId") Long projectId);

    @Delete("DELETE FROM reports WHERE project_id = #{projectId}")
    int hardDeleteReports(@Param("projectId") Long projectId);

    @Delete("DELETE FROM burndown_snapshots WHERE sprint_id = #{sprintId}")
    int hardDeleteBurndownOfSprint(@Param("sprintId") Long sprintId);

    @Delete("DELETE FROM delivery_daily_snapshots WHERE sprint_id = #{sprintId}")
    int hardDeleteDeliveryOfSprint(@Param("sprintId") Long sprintId);

    /** 项目名下的交付快照是按 project_id 存的（同时带 sprint_id），彻底删项目时按它清。 */
    @Delete("DELETE FROM delivery_daily_snapshots WHERE project_id = #{projectId}")
    int hardDeleteDeliveryOfProject(@Param("projectId") Long projectId);

    /** 项目名下的"从属记录"（快照 / 变更申请 / 版本 / 评论 / 附件 / 工时……）按 issue_id 清。 */
    @Delete("""
        <script>
        DELETE FROM ${table} WHERE issue_id IN (SELECT id FROM issues WHERE project_id = #{projectId})
        </script>
        """)
    int hardDeleteIssueChildren(@Param("table") String table, @Param("projectId") Long projectId);

    @Delete("""
        <script>
        DELETE FROM ${table} WHERE project_id = #{projectId}
        </script>
        """)
    int hardDeleteProjectChildren(@Param("table") String table, @Param("projectId") Long projectId);

    @Delete("DELETE FROM projects WHERE id = #{id}")
    int hardDeleteProject(@Param("id") Long id);

    @Delete("DELETE FROM sprints WHERE id = #{id}")
    int hardDeleteSprint(@Param("id") Long id);

    @Delete("""
        <script>
        DELETE FROM ${table} WHERE issue_id = #{issueId}
        </script>
        """)
    int hardDeleteChildrenOfIssue(@Param("table") String table, @Param("issueId") Long issueId);

    @Delete("DELETE FROM issues WHERE id = #{id}")
    int hardDeleteIssue(@Param("id") Long id);

    /** 这个项目里还有没有活着的行（彻底删除前的流量体检用）。 */
    @Select("SELECT COUNT(*) FROM projects WHERE `key` = #{key} AND deleted = 0 AND id <> #{exceptId}")
    long countLiveProjectWithKey(@Param("key") String key, @Param("exceptId") Long exceptId);
}
