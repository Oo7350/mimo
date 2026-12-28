package com.mimo.mapper;

import lombok.Data;
import org.apache.ibatis.annotations.*;
import java.util.List;

@Mapper
public interface ReportActionMapper {
    @Data
    class Action {
        private String code;
        private Long issueId;
        private String issueKey;
        private String title;
        private String status;
        private String assignee;
        private String sprint;
    }

    @Select("""
            SELECT a.topic_code AS code, i.id AS issue_id, i.issue_key, i.title, i.status,
                   u.username AS assignee, s.name AS sprint
            FROM report_actions a
            JOIN reports r ON r.id = a.report_id
            LEFT JOIN issues i ON i.id = a.issue_id AND i.project_id = r.project_id AND i.deleted = 0
            LEFT JOIN users u ON u.id = i.assignee_id AND u.deleted = 0
            LEFT JOIN sprints s ON s.id = i.sprint_id AND s.project_id = r.project_id AND s.deleted = 0
            WHERE a.report_id = #{id} ORDER BY a.created_at DESC, a.issue_id DESC
            """)
    List<Action> list(@Param("id") Long id);

    @Select("SELECT issue_id FROM report_actions WHERE report_id=#{id} AND topic_code=#{code} FOR UPDATE")
    Long find(@Param("id") Long id, @Param("code") String code);

    @Insert("INSERT INTO report_actions(report_id,topic_code,issue_id) VALUES(#{id},#{code},#{issueId})")
    int link(@Param("id") Long id, @Param("code") String code, @Param("issueId") Long issueId);
}
