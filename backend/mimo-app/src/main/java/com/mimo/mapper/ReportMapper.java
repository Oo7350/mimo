package com.mimo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mimo.entity.Report;
import com.mimo.entity.IssueVersion;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface ReportMapper extends BaseMapper<Report> {
    @Select("SELECT evidence_json FROM reports WHERE id = #{id}")
    String evidence(@Param("id") Long id);

    @Select("""
            SELECT r.issue_id, r.round_no, r.reviewed_at FROM issue_reviews r
            JOIN issues i ON i.id = r.issue_id
            WHERE i.project_id = #{project} AND i.deleted = 0 AND r.status = 'APPROVED'
              AND r.reviewed_at < #{end}
            ORDER BY r.issue_id, r.round_no DESC
            """)
    List<com.mimo.entity.IssueReview> approvedReviews(@Param("project") Long project,
                                                      @Param("end") LocalDateTime end);

    @Select("SELECT * FROM reports WHERE id = #{id} FOR UPDATE")
    Report lockDraft(@Param("id") Long id);

    // One snapshot per card at cutoff, plus explicit completions in the period.
    @Select("""
            SELECT v.issue_id, v.version_no, v.snapshot_json, v.source, v.created_at
            FROM issue_versions v JOIN issues i ON i.id = v.issue_id
            WHERE i.project_id = #{project} AND i.deleted = 0 AND i.created_at < #{end}
              AND v.created_at < #{end}
              AND ((v.source = 'COMPLETED' AND v.created_at >= #{start})
                OR v.version_no = (SELECT MAX(x.version_no) FROM issue_versions x
                                   WHERE x.issue_id = i.id AND x.created_at < #{end}))
            ORDER BY v.issue_id, v.version_no
            """)
    List<IssueVersion> history(@Param("project") Long project, @Param("start") LocalDateTime start,
                               @Param("end") LocalDateTime end);

    @Select("""
            SELECT v.issue_id, v.created_at FROM issue_versions v JOIN issues i ON i.id = v.issue_id
            WHERE i.project_id = #{project} AND i.deleted = 0 AND v.source = 'COMPLETED'
              AND v.created_at >= #{start} AND v.created_at < #{end}
            """)
    List<IssueVersion> completions(@Param("project") Long project, @Param("start") LocalDateTime start,
                                   @Param("end") LocalDateTime end);
}
